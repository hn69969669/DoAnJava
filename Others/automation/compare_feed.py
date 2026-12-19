"""Compare two packaged builds against copies of one disposable database."""
import argparse
from contextlib import ExitStack
import hashlib
import json
from pathlib import Path
import shutil
import tempfile
from zipfile import ZipFile

from benchmark_latency import measure, seed, summary
from verify import ROOT, Tags, check, find_tools, running_jar


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--before", type=Path, required=True)
    parser.add_argument("--after", type=Path, default=ROOT / "target/goc-tin-0.1.0-SNAPSHOT.jar")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--mixed", action="store_true", help="Interleave four feeds, share every fifth story")
    parser.add_argument("--repeat-rare", action="store_true", help="Repeat rare case, reverse client order")
    args = parser.parse_args()
    if args.output.exists():
        parser.error("Choose a new output file")
    java, _, env = find_tools()
    catalog = [{"key": f"bench-{i}", "publisher": "Fixture", "label": f"Nguồn {i}",
                "url": f"https://example.invalid/{i}"} for i in range(4)]
    env.update(YOUTUBE_API_KEY="", SPRING_DATASOURCE_USERNAME="sa", SPRING_DATASOURCE_PASSWORD="",
               SPRING_APPLICATION_JSON=json.dumps({"app": {"catalog": {"rss": catalog}}}))
    jars = {"before": args.before, "after": args.after}
    data = {"sha256": {k: hashlib.sha256(v.read_bytes()).hexdigest() for k, v in jars.items()}}
    with tempfile.TemporaryDirectory(prefix="goctin-pair-") as folder, ExitStack() as stack:
        base = Path(folder)
        shutil.copyfile(args.before, base / "app.jar")
        with ZipFile(args.before) as jar:
            h2, = (n for n in jar.namelist() if n.startswith("BOOT-INF/lib/h2-") and n.endswith(".jar"))
            (base / "h2.jar").write_bytes(jar.read(h2))
        with running_jar(java, env, base, "default") as (get, post):
            sources = Tags(get("/sources")).values("data-source-id")
            check(len(sources) == 4, "Expected four fixture feeds")
            for source in sources if args.mixed else sources[:1]:
                post(f"/sources/{source}/follow", following="true")
        seed(java, env, base, 0, 15000, mixed=args.mixed)
        data["mixed"] = args.mixed
        clients = {}
        for name, jar in jars.items():
            work = base / name
            work.mkdir()
            shutil.copyfile(jar, work / "app.jar")
            shutil.copyfile(base / "normal.mv.db", work / "normal.mv.db")
            clients[name] = stack.enter_context(running_jar(java, env, work, "default"))
        cases = [("no_filter", "", 0), ("common", "bài", 0),
                                  ("rare", "thiên thể", 0), ("rare_second", "thiên thể", 1)]
        if args.mixed:
            cases.extend([("deep", "", 500), ("common_deep", "bài", 500), ("subset", "", 0),
                          ("subset_rare", "thiên thể", 0), ("no_match", "từ không tồn tại", 0)])
        if args.mixed:
            cases[4:4] = [("fold", "", 0), ("archive", "", 0), ("single", "", 0)]
        if args.repeat_rare:
            clients = dict(reversed(list(clients.items())))
            cases = [case for case in cases if case[0] == "rare"]
        subset = False
        for label, rule, page in cases:
            if label == "subset":
                subset = True
                for get, post in clients.values():
                    for source in sources[2:]:
                        post(f"/sources/{source}/follow", following="false")
            for get, post in clients.values():
                post("/filters", include=rule, exclude="")
            samples = {key: [] for key in clients}
            step = 500 if rule == "thiên thể" else 1
            ids = [str(1000000 + i) for i in range(15000, 0, -step)
                   if not subset or i % 4 < 2 or (i % 5 == 0 and (i + 1) % 4 < 2)]
            expected = [] if label == "no_match" else ids[20*page:20*(page+1)]
            url = f"/?page={page}" if args.mixed else f"/?source={sources[0]}&page={page}"
            if label in ("fold","archive"):
                url = ("/archive" if label == "archive" else "/") + "?q=thien+the"
                expected = [str(1000000+i) for i in range(15000,5000,-500)]
            if label == "single":
                url = "/?source=" + sources[0]
                expected = [str(1000000+i) for i in range(15000,0,-1) if i%4==0 or (i%5==0 and (i+1)%4==0)][:20]
            data.setdefault("verified_ids", {})[label] = expected
            for trial in range(23):
                for name in list(clients)[::1 if trial % 2 == 0 else -1]:
                    get = clients[name][0]

                    if trial == 0:
                        print(f"Start {label}/{name}", flush=True)
                    elapsed, html = measure(lambda: get(url, timeout=90))

                    check(Tags(html).values("data-item-id") == expected, f"Wrong order for {name}/{label}")
                    if trial >= 3:
                        samples[name].append(elapsed)
            data[label] = {key: summary(values) for key, values in samples.items() if values}
            print(label, [v["median_ms"] for v in data[label].values()], flush=True)
        sessions = {}
        for name, (get, post) in clients.items():
            post("/filters", include="", exclude="")
            times = []
            for trial in range(23):
                token = Tags(get("/sources")).csrf()
                ms, page = measure(lambda: get("/sessions", {"_csrf": token, "size": 5}, timeout=90))
                sid, = Tags(page).values("data-session-id")
                check(Tags(page).values("data-current-id") == ["1015000"], "Session order")
                post(f"/sessions/{sid}/end")
                if trial >= 3:
                    times.append(ms)
            sessions[name] = summary(times)
        data["session"] = sessions
    with args.output.open("x", encoding="utf-8") as out:
        json.dump(data, out, indent=2)


if __name__ == "__main__":
    main()
