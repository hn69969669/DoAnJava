"""Measure the packaged JAR with a loopback HTTPS RSS stub and disposable H2."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from datetime import datetime, timezone
import hashlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import shutil
import ssl
from statistics import median
import subprocess
import tempfile
import threading
import time
from zipfile import ZipFile

from verify import ROOT, Tags, check, find_tools, running_jar


@contextmanager
def rss_stub(work, java, openssl):
    cert, key, trust = (work / name for name in ("cert.pem", "key.pem", "trust.p12"))
    subprocess.run([openssl, "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-days", "1",
                    "-subj", "/CN=localhost", "-addext", "subjectAltName=IP:127.0.0.1",
                    "-keyout", str(key), "-out", str(cert)], check=True, capture_output=True)
    keytool = Path(java).with_name("keytool.exe" if Path(java).suffix == ".exe" else "keytool")
    subprocess.run([str(keytool), "-importcert", "-noprompt", "-alias", "bench", "-file", str(cert),
                    "-keystore", str(trust), "-storetype", "PKCS12", "-storepass", "bench-local"],
                   check=True, capture_output=True)
    delays = [0.0] * 4
    started = threading.Event()
    calls = []

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            index = int(self.path.removeprefix("/"))
            calls.append(index)
            started.set()
            time.sleep(delays[index])
            items = "".join(
                f"<item><title>Fixture {index}-{sequence}</title>"
                f"<link>https://example.invalid/articles/{index}/{sequence}</link>"
                f"<guid isPermaLink='false'>{index}-{sequence}</guid></item>"
                for sequence in range(40))
            data = ("<rss version='2.0'><channel><title>Fixture</title>"
                    "<link>https://example.invalid/</link><description>Fixture</description>"
                    + items + "</channel></rss>").encode()
            try:
                self.send_response(200)
                self.send_header("Content-Type", "application/rss+xml")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)
            except (ConnectionError, ssl.SSLError):
                pass  # The timeout case deliberately disconnects.

        def log_message(self, *args):
            pass

    with ThreadingHTTPServer(("127.0.0.1", 0), Handler) as server:
        tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        tls.load_cert_chain(cert, key)
        server.socket = tls.wrap_socket(server.socket, server_side=True)
        worker = threading.Thread(target=server.serve_forever, daemon=True)
        worker.start()
        try:
            yield server.server_port, trust, delays, started, calls
        finally:
            server.shutdown()
            worker.join()


def measure(request):
    start = time.perf_counter()
    result = request()
    return round(1000 * (time.perf_counter() - start), 1), result


def summary(values):
    return {"p95_ms": sorted(values)[(95*len(values)-1)//100], "timeouts": 0, "samples_ms": values, "median_ms": median(values), "min_ms": min(values), "max_ms": max(values)}


def sync_benchmark(java, env, work, delays, started, calls, repetitions):
    result = {}
    with running_jar(java, env, work, "default") as (get, post):
        for source in Tags(get("/sources")).values("data-source-id"):
            post(f"/sources/{source}/follow", following="true")
        check("4 nguồn, 0 nguồn lỗi" in post("/sources/sync"), "RSS warm-up failed")
        for name, scenario in (("fast", [0.0] * 4), ("250ms_each", [0.25] * 4),
                               ("one_slow", [2.0, 0.0, 0.0, 0.0]), ("one_timeout", [13.0, 0.0, 0.0, 0.0])):
            delays[:] = scenario
            values = []
            for _ in range(1 if name == "one_timeout" else repetitions):
                token = Tags(get("/sources")).csrf()
                calls.clear()
                elapsed, body = measure(lambda: get("/sources/sync", {"_csrf": token}, timeout=30))
                expected = "3 nguồn, 1 nguồn lỗi" if name == "one_timeout" else "4 nguồn, 0 nguồn lỗi"
                check(expected in body and calls == [0, 1, 2, 3], "Unexpected RSS result or request order")
                if name == "one_timeout":
                    check("Hết thời gian tải RSS" in body, "Expected request timeout")
                    check(len(Tags(get("/?source=" + Tags(body).values("data-source-id")[0]))
                              .values("data-item-id")) == 20, "Timed-out source lost prior articles")
                values.append(elapsed)
            result[name] = summary(values)
            print(f"RSS {name}: {result[name]['median_ms']:.1f} ms", flush=True)
        delays[:] = [2.0, 0.0, 0.0, 0.0]
        token = Tags(get("/sources")).csrf()
        started.clear()
        with ThreadPoolExecutor(max_workers=1) as pool:
            sync = pool.submit(measure, lambda: get("/sources/sync", {"_csrf": token}, timeout=30))
            check(started.wait(5), "Slow stub request did not start")
            elapsed, page = measure(lambda: get("/"))
            check(not sync.done() and len(Tags(page).values("data-item-id")) == 20,
                  "Bản tin did not return while sync was waiting")
            sync_ms, body = sync.result()
            check("4 nguồn, 0 nguồn lỗi" in body, "Concurrent sync failed")
        result["concurrent_read"] = {"feed_ms": elapsed, "sync_ms": sync_ms}
        # Measure the UI's redirect separately from the time spent fetching RSS.
        token = Tags(get("/sources")).csrf()
        calls.clear()
        started.clear()
        begin = time.monotonic()
        response_ms, page = measure(lambda: get("/sources/sync", {"_csrf": token, "background": "true"}))
        check(started.wait(5) and 'data-sync-running="true"' in page, "Expected pending RSS job")
        check("Đang có lượt đồng bộ" in post("/sources/sync", background="true"), "Duplicate accepted")
        while time.monotonic() - begin < 15:
            page = get("/sources")
            if 'data-sync-running="false"' in page:
                break
            time.sleep(0.1)
        check("4 nguồn, 0 nguồn lỗi" in page and calls == [0, 1, 2, 3], "Background RSS failed or repeated")
        result["background"] = {"response_ms": response_ms, "observed_done_ms": (time.monotonic() - begin) * 1000}
    return result


def seed(java, env, work, previous, count, mixed=False):
    sql = f"""
    INSERT INTO content_item(id,platform,item_type,identity_key,publisher,title,excerpt,original_url,first_seen,updated_at,available)
    SELECT 1000000+x, 'NEWS','ARTICLE','bench-'||x,'Fixture',
      CASE WHEN MOD(x,500)=0 THEN 'Bài thiên thể ' ELSE 'Bài phổ biến ' END || x,
      'Trích đoạn giả lập dùng để đo toàn bộ đường đi của bộ lọc Java.',
      'https://example.invalid/bench/'||x,
      DATEADD('SECOND', x, TIMESTAMP '2026-01-01 00:00:00'),
      TIMESTAMP '2026-01-01 00:00:00', TRUE
    FROM SYSTEM_RANGE({previous + 1},{count});
    """
    if mixed:
        sql += f"""
        INSERT INTO item_source(item_id,source_id)
        SELECT c.id,s.id FROM content_item c CROSS JOIN source_target s
        WHERE c.id BETWEEN {1000001 + previous} AND {1000000 + count}
          AND (s.catalog_key=CONCAT('bench-',MOD(c.id,4))
               OR (MOD(c.id,5)=0 AND s.catalog_key=CONCAT('bench-',MOD(c.id+1,4))));
        """
    else:
        sql += f"""
    INSERT INTO item_source(item_id,source_id)
    SELECT id,(SELECT id FROM source_target WHERE catalog_key='bench-0') FROM content_item
    WHERE id BETWEEN {1000001 + previous} AND {1000000 + count};
    """
    (work / "seed.sql").write_text(sql, encoding="utf-8")
    process = subprocess.run([java, "-cp", "h2.jar", "org.h2.tools.Shell", "-url",
                              "jdbc:h2:file:./normal;IFEXISTS=TRUE", "-user", "sa", "-password", "",
                              "-sql", "RUNSCRIPT FROM 'seed.sql' CHARSET 'UTF-8'"],
                             cwd=work, env=env, check=True, capture_output=True, text=True)
    check("Error:" not in process.stdout, "H2 fixture seed failed: " + process.stdout)


def feed_benchmark(java, env, work, counts, repetitions):
    result = {}
    previous = 0
    for count in counts:
        seed(java, env, work, previous, count)
        previous = count
        with running_jar(java, env, work, "default") as (get, post):
            source = Tags(get("/sources")).values("data-source-id")[0]
            cases = [("no_filter", "", 0, 20), ("common", "bài", 0, 20),
                     ("rare", "thiên thể", 0, min(20, count // 500)), ("no_match", "không xuất hiện", 0, 0)]
            if count // 500 > 20:
                cases.append(("rare_page_2", "thiên thể", 1, min(20, count // 500 - 20)))
            rows = {}
            for label, rule, page_number, expect in cases:
                post("/filters", include=rule, exclude="")
                url = f"/?source={source}&page={page_number}"
                values = []
                for trial in range(repetitions + 1):
                    elapsed, page = measure(lambda: get(url, timeout=120))
                    check(len(Tags(page).values("data-item-id")) == expect, f"Wrong card count for {label}")
                    if trial:
                        values.append(elapsed)
                rows[label] = summary(values) | {"cards": expect}
                print(f"Bản tin {count} {label}: {rows[label]['median_ms']:.1f} ms", flush=True)
            result[str(count)] = rows
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, default=ROOT / "target/goc-tin-0.1.0-SNAPSHOT.jar")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--rows", type=int, nargs="+", default=[1000, 5000, 15000])
    parser.add_argument("--repetitions", type=int, default=5)
    parser.add_argument("--openssl", default="openssl")
    args = parser.parse_args()
    if args.rows != sorted(set(args.rows)) or args.rows[0] < 500 or args.repetitions < 2:
        parser.error("Use increasing fixture counts (at least 500) and at least two repetitions.")
    if args.output.exists():
        parser.error("Choose a new output file.")
    java, _, base_env = find_tools()
    with tempfile.TemporaryDirectory(prefix="goctin-latency-") as temporary:
        work = Path(temporary)
        shutil.copyfile(args.jar, work / "app.jar")
        with ZipFile(work / "app.jar") as jar:
            library, = (name for name in jar.namelist() if name.startswith("BOOT-INF/lib/h2-") and name.endswith(".jar"))
            (work / "h2.jar").write_bytes(jar.read(library))
        with rss_stub(work, java, args.openssl) as (port, trust, delays, started, calls):
            catalog = [{"key": f"bench-{i}", "publisher": "RSS fixture", "label": f"Nguồn {i + 1}",
                        "url": f"https://127.0.0.1:{port}/{i}"} for i in range(4)]
            env = dict(base_env, YOUTUBE_API_KEY="", SPRING_DATASOURCE_USERNAME="sa", SPRING_DATASOURCE_PASSWORD="",
                       SPRING_APPLICATION_JSON=json.dumps({"app": {"catalog": {"rss": catalog}}}))
            env["JAVA_TOOL_OPTIONS"] = (base_env.get("JAVA_TOOL_OPTIONS", "") +
                                        f' -Djavax.net.ssl.trustStore="{trust}"'
                                        " -Djavax.net.ssl.trustStorePassword=bench-local")
            sync = sync_benchmark(java, env, work, delays, started, calls, args.repetitions)
            feed = feed_benchmark(java, env, work, args.rows, args.repetitions)
        sha = hashlib.sha256()
        with (work / "app.jar").open("rb") as artifact:
            for chunk in iter(lambda: artifact.read(1024 * 1024), b""):
                sha.update(chunk)
        result = {"timestamp_utc": datetime.now(timezone.utc).isoformat(),
                  "jar_sha256": sha.hexdigest(),
                  "repetitions": args.repetitions, "rss": sync, "feed": feed}
    with args.output.open("x", encoding="utf-8") as output:
        json.dump(result, output, ensure_ascii=False, indent=2)
        output.write("\n")


if __name__ == "__main__":
    main()
