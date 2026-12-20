"""Build Java 21 and run demo acceptance without publisher accounts/network."""
import argparse
from contextlib import contextmanager
from html.parser import HTMLParser
import http.cookiejar
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[2]


def verification_env(env, *, allow_youtube_key=False):
    """Keep personal YouTube credentials out of test subprocesses."""
    result = {name: value for name, value in env.items()
              if name.upper() != "YOUTUBE_API_KEY" and not name.upper().startswith((
                  "GOCTIN_YOUTUBE_", "GOCTIN_TRANSLATION_", "APP_TRANSLATION_", "APP_YOUTUBE_"))}
    result["GOCTIN_YOUTUBE_SYNC_ENABLED"] = "false"
    if allow_youtube_key and env.get("YOUTUBE_API_KEY"):
        result["YOUTUBE_API_KEY"] = env["YOUTUBE_API_KEY"]
    return result


def find_tools():
    env = os.environ.copy()
    suffix = ".exe" if os.name == "nt" else ""
    if env.get("JAVA_HOME"):
        java_bin = Path(env["JAVA_HOME"]) / "bin"
        java = java_bin / ("java" + suffix)
        javac = java_bin / ("javac" + suffix)
    else:
        java = shutil.which("java")
        javac = shutil.which("javac")
    if not java or not javac or not Path(java).is_file() or not Path(javac).is_file():
        raise SystemExit("Set JAVA_HOME to a full JDK 21 with java and javac (see README.md).")
    actual = subprocess.check_output([str(java), "-version"], text=True, stderr=subprocess.STDOUT,
                                     env=verification_env(env))
    if not re.search(r'version "21(?:[.\-"]|$)', actual):
        raise SystemExit("Goc Tin requires JDK 21. Set JAVA_HOME as shown in README.md. Found: " + actual.splitlines()[0])
    wrapper = [str(ROOT / "mvnw.cmd")] if os.name == "nt" else ["sh", str(ROOT / "mvnw")]
    return str(java), wrapper, env


class Tags(HTMLParser):
    def __init__(self, html):
        super().__init__()
        self.attrs = []
        self.feed(html)

    def handle_starttag(self, tag, attrs):
        self.attrs.append((tag, dict(attrs)))

    def values(self, name):
        return [args[name] for _, args in self.attrs if name in args]

    def csrf(self):
        return next(args["value"] for tag, args in self.attrs
                    if tag == "input" and args.get("name") == "_csrf")


@contextmanager
def running_jar(java, env, working, profile, publisher_timeout=12, *, library=None, cookies=None,
                allow_youtube_key=False, use_stored_key=False):
    if use_stored_key and (profile != "default" or allow_youtube_key):
        raise ValueError("Stored key requires a manual, non-demo run without an environment key")
    filename = "normal" if profile == "default" else profile
    logfile = working / ((f"{filename}-{library}" if library else filename) + ".log")
    active = "m4" if profile == "default" and (use_stored_key or allow_youtube_key) else profile
    args = [java, "-jar", "app.jar", f"--spring.profiles.active={active}", "--server.port=0",
            "--server.address=127.0.0.1", "--app.sync.scheduled-enabled=false",
            "--GOCTIN_YOUTUBE_SYNC_ENABLED=false", "--app.youtube.public-sync-enabled=false",
            "--app.open-browser=false", "--app.translation.enabled=false"]
    if not use_stored_key:
        args.append(f"--app.youtube.api-key-file={working.resolve() / 'test-api-key'}")
    if library is None:
        args.append(f"--spring.datasource.url=jdbc:h2:file:./{filename};WRITE_DELAY=0")
    else:
        args.extend([f"--app.library={library}", "--app.data-root=./data/v2"])
    with logfile.open("wb") as out:
        child_env = verification_env(env, allow_youtube_key=allow_youtube_key and profile == "default")
        process = subprocess.Popen(args, cwd=working, env=child_env, stdout=out, stderr=subprocess.STDOUT)
    try:
        deadline = time.monotonic() + 100
        browser = urllib.request.build_opener(urllib.request.ProxyHandler({}),
            urllib.request.HTTPCookieProcessor(cookies))
        port = None

        def get(path, data=None, timeout=12):
            payload = None if data is None else urllib.parse.urlencode(data).encode("utf-8")
            with browser.open(f"http://127.0.0.1:{port}" + path, payload, timeout=timeout) as response:
                return response.read().decode("utf-8")

        def post(path, **data):
            token = Tags(get("/sources")).csrf()
            return get(path, dict(data, _csrf=token), timeout=publisher_timeout)

        while process.poll() is None and time.monotonic() < deadline:
            logs = logfile.read_text(encoding="utf-8", errors="replace")
            match = re.search(r"Tomcat started on port (\d+)", logs)
            if match and "Started GocTinApplication" in logs:
                port = match.group(1)
                try:
                    # Spring Boot logs "Started" before the catalog ApplicationRunner finishes.
                    ready = bool(Tags(get("/sources", timeout=2)).values("data-source-id"))
                except (OSError, urllib.error.URLError):
                    ready = False
                if ready:
                    break
            time.sleep(.35)
        else:
            tail = logfile.read_text(encoding="utf-8", errors="replace").splitlines()[-1:]
            raise RuntimeError("JAR or catalog not ready: " + (tail[0] if tail else "no boot log"))
        yield get, post
    finally:
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def demo_smoke(java, env, jar, live_rss=False):
    with tempfile.TemporaryDirectory(prefix="goctin-replay-") as path:
        working = Path(path)
        shutil.copyfile(jar, working / "app.jar")
        with running_jar(java, env, working, "demo") as (get, post):
            source_page = get("/sources")
            sources = Tags(source_page).values("data-source-id")
            check(len(sources) == 2 and "Dữ liệu mô phỏng" in source_page, "Expected 2 demo sources.")
            check(not Tags(get("/")).values("data-item-id"), "Fresh demo DB should be empty.")
            for source in sources:
                post(f"/sources/{source}/follow", following="true")
            for _ in range(2):
                post("/sources/sync")
                page = get("/")
                check(len(Tags(page).values("data-item-id")) == 4 and
                    page.count("Thực hành Java với dữ liệu RSS") == 1 and
                    "Bản tin mẫu · Công nghệ" in page and "Bản tin mẫu · Trang chủ" in page,
                    "Demo RSS counts or provenance regressed.")
            post("/filters", include="Java", exclude="khuyến mãi")
            item_ids = Tags(get("/")).values("data-item-id")
            check(len(item_ids) == 1, "Demo keyword filtering regressed.")
            bad = post("/filters", include="x"*121, exclude="")
            check("Bộ lọc trước đó vẫn được giữ." in bad and
                Tags(get("/")).values("data-item-id") == item_ids, "Invalid filter replaced saved rules.")
            post(f"/items/{item_ids[0]}/state", field="saved", value="true", view="feed")
            check(Tags(get("/saved")).values("data-item-id") == item_ids, "Saved state missing.")
            session = post("/sessions", size=5)
            check(Tags(session).values("data-session-status") == ["OPEN"] and "0/1" in session,
                "Demo session should open with 1 eligible article.")
            session_id, = Tags(session).values("data-session-id")
            videos = Tags(post("/videos/sync")).values("data-video-id")
            check(len(videos) == 2, "Demo video fixture missing.")
            refreshed = post("/videos/sync")
            check("Đã cập nhật 2 video." in refreshed and Tags(refreshed).values("data-video-id") == videos,
                "Demo video replay did not refresh idempotently.")
        with running_jar(java, env, working, "demo") as (get, post):
            check(Tags(get("/")).values("data-item-id") == item_ids and
                Tags(get("/saved")).values("data-item-id") == item_ids, "Rules or bookmark lost on restart.")
            check(Tags(get("/sessions")).values("data-session-id") == [session_id] and
                Tags(get("/videos")).values("data-video-id") == videos, "Session or video lost on restart.")
            finished = post(f"/sessions/{session_id}/action", position=0, action="READ")
            check(Tags(finished).values("data-session-status") == ["COMPLETED"] and "1/1" in finished,
                "Resumed session did not complete.")
        print("PASS M0–M4: packaged JAR, demo RSS x2, filter/error, saved, session across restart, videos x2.", flush=True)
        with running_jar(java, env, working, "default", publisher_timeout=25) as (get, post):
            page = get("/sources")
            labels = ["VnExpress", "Thanh Niên", "Dân trí", "Nhân Dân", "NASA", "NIST", "NOAA"]
            ids = Tags(page).values("data-source-id")
            check(len(ids) == len(labels) and all(label in page for label in labels) and
                "Dữ liệu mô phỏng" not in page and not Tags(get("/")).values("data-item-id"),
                "Normal profile should start with 7 live entries and no demo data.")
            video = get("/videos")
            check("Kênh đã đăng ký" in video and not Tags(video).values("data-video-id")
                  and all(x not in video for x in ("/videos/sync", "/videos/api-key", "Channel ID")),
                  "Normal mode must only show subscriptions.")
            try:
                post("/videos/sync", channel="UC0000000000000000000000")
            except urllib.error.HTTPError as exc:
                check(exc.code == 404, "Unexpected public sync status")
            else:
                raise RuntimeError("Public sync exposed in normal mode")
            check(all(reason in page for reason in ("Chưa xác minh RSS", "Chờ phê duyệt API",
                  "Chưa cấu hình quyền và ngân sách")), "M5 eligibility labels missing.")
            print("PASS M4/M5 gates: isolated normal DB, no YouTube key, M5 explicitly disabled.", flush=True)
            if live_rss:
                failures = []
                for label, sid in zip(labels, ids):
                    post(f"/sources/{sid}/follow", following="true")
                    result = post("/sources/sync", id=sid)
                    count = len(Tags(get(f"/?source={sid}")).values("data-item-id"))
                    ok = "Đã đồng bộ 1 nguồn, 0 nguồn lỗi." in result and count > 0
                    print(f"{'PASS' if ok else 'UNVERIFIED'} RSS {label}: {count} articles on page 1.", flush=True)
                    if not ok:
                        failures.append(label)
                check(not failures, "Live RSS failed: " + ", ".join(failures))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--offline", action="store_true", help="Maven offline after dependencies have been cached.")
    parser.add_argument("--live-rss", action="store_true", help="Additionally fetch each of the 7 public RSS feeds once.")
    args = parser.parse_args()
    java, wrapper, env = find_tools()
    env = {k: v for k, v in verification_env(env).items()
           if not k.upper().startswith(("SPRING_", "APP_", "SERVER_"))}
    cmd = wrapper + ["-B", "-ntp"] + (["-o"] if args.offline else []) + ["verify"]
    subprocess.run(cmd, cwd=ROOT, env=env, check=True, timeout=600)
    demo_smoke(java, env, ROOT / "target" / "goc-tin-0.1.0-SNAPSHOT.jar", args.live_rss)


if __name__ == "__main__":
    main()
