"""Exercise named libraries with one browser cookie jar and disposable H2 files."""
import http.cookiejar
from pathlib import Path
import shutil
import tempfile

from verify import ROOT, Tags, check, find_tools, running_jar


def main():
    java, _, env = find_tools()
    for name in tuple(env):
        if name.upper().startswith(("SPRING_", "SERVER_", "APP_", "GOCTIN_YOUTUBE_")):
            del env[name]
    env["YOUTUBE_API_KEY"] = ""
    cookies = http.cookiejar.CookieJar()
    with tempfile.TemporaryDirectory(prefix="goctin-library-") as temporary:
        work = Path(temporary)
        shutil.copyfile(ROOT / "target/goc-tin-0.1.0-SNAPSHOT.jar", work / "app.jar")

        old = work / "data/libraries/library-hoc-tap/demo.mv.db"
        old.parent.mkdir(parents=True)
        old.write_bytes(b"legacy")
        def open_library(mode, name):
            return running_jar(java, env, work, mode, library=name, cookies=cookies)

        def empty(get):
            for page, marker in [("/", "data-item-id"), ("/saved", "data-item-id"),
                                 ("/sessions", "data-session-id")]:
                check(not Tags(get(page)).values(marker), "State leaked across libraries")

        with open_library("demo", "hoc-tap") as (get, post):
            page = get("/sources")
            check("Hồ sơ · hoc-tap" in page and 'data-library-storage="goctin.v2.demo.hoc-tap."' in page,
                  "Study library not identified")
            for source in Tags(page).values("data-source-id"):
                post(f"/sources/{source}/follow", following="true")
            post("/sources/sync")
            articles = Tags(get("/")).values("data-item-id")
            check(len(articles) == 4, "Demo import failed")
            post(f"/items/{articles[0]}/state", field="saved", value="true", view="feed")
            post("/filters", include="Java", exclude="khuyến mãi")
            source_ids = ",".join(Tags(page).values("data-source-id"))
            custom = dict(size=6, sources=source_ids, include="JavaScript", exclude="")
            preview = post("/sessions", preview="true", **custom)
            ids = Tags(preview).values("data-preview-id")
            check(len(ids) == 1 and "JavaScript cho trang đọc tin" in preview, "Independent preview")
            custom["include"] = ""
            check(Tags(post("/sessions", preview="true", **custom)).values("data-preview-id") == articles,
                  "Blank terms should include all stories once")
            check(len(Tags(get("/")).values("data-item-id")) == 1, "Rules overwritten by preview")
            custom["include"] = "JavaScript"
            started = post("/sessions", **custom)
            check(Tags(started).values("data-current-id") == ids, "Preview and start differ")
            sessions = Tags(started).values("data-session-id")
            post("/filters", include="", exclude="")
            check(len(sessions) == 1, "Expected an active session")
            study_cookie = next(cookie.value for cookie in cookies if cookie.name == "GOCTIN2-demo-hoc-tap")

            with open_library("demo", "ca-nhan") as (other, other_post):
                check('data-library-storage="goctin.v2.demo.ca-nhan."' in other("/sources"), "Storage key shared")
                empty(other)
                other_post("/filters", include="không khớp", exclude="")
                check(Tags(get("/saved")).values("data-item-id") == articles[:1],
                      "Study bookmark vanished while the other library ran")
                values = {cookie.name: cookie.value for cookie in cookies}
                check(values.get("GOCTIN2-demo-hoc-tap") == study_cookie
                      and bool(values.get("GOCTIN2-demo-ca-nhan")), "Session cookies interfered")

        with open_library("default", "hoc-tap") as (get, _):
            check('data-library-storage="goctin.v2.normal.hoc-tap."' in get("/sources"), "Mode shares storage key")
            empty(get)
            check(any(cookie.name == "GOCTIN2-normal-hoc-tap" for cookie in cookies), "Mode shares cookie name")

        with open_library("demo", "hoc-tap") as (get, _):
            check(Tags(get("/")).values("data-item-id") == articles
                  and Tags(get("/saved")).values("data-item-id") == articles[:1]
                  and Tags(get("/sessions")).values("data-session-id") == sessions,
                  "Reopening lost study data")
        with open_library("personal", "hoc-tap") as (get, _):
            page = get("/sources")
            check("Cá nhân" in page and "goctin.v2.personal.hoc-tap." in page, "Personal mode")
            empty(get)
            check(any(c.name == "GOCTIN2-personal-hoc-tap" for c in cookies), "Personal cookie")
        check(old.read_bytes() == b"legacy", "Touched legacy library")
        paths = {path.relative_to(work).as_posix() for path in work.rglob("*.mv.db") if path != old}
        check(paths == {"data/v2/demo/library-hoc-tap/goctin.mv.db", "data/v2/normal/library-hoc-tap/goctin.mv.db", "data/v2/personal/library-hoc-tap/goctin.mv.db",
                        "data/v2/demo/library-ca-nhan/goctin.mv.db"}, "Wrong database paths")
    print("PASS: concurrent libraries, distinct cookies and storage keys, four DBs, state survived restart.")


if __name__ == "__main__":
    main()
