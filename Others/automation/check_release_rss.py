"""Optional acceptance on public sites. No personal library, OAuth, key or translation."""
import hashlib
import html
import json
from pathlib import Path
import re
import shutil
import sys
import tempfile
from datetime import datetime, timezone
from verify import find_tools, running_jar, Tags, check


def catalog(page):
    return [(sid, html.unescape(name)) for sid, name in
            re.findall(r'data-source-id="(\d+)".*?<h3>([^<]+)</h3>', page, re.S)]


def stories(get, sid):
    items = {}
    for page in range(100):
        listing = get(f"/?source={sid}&page={page}")
        cards = re.findall(r'data-item-id="(\d+)"(.*?)</article>', listing, re.S)
        for item, card in cards:
            tags = Tags(card)
            original = next(a["href"] for _, a in tags.attrs if a.get("class") == "original")
            link = next(a["href"] for _, a in tags.attrs if a.get("class") == "headline")
            check(link.startswith(f"/items/{item}/read"), "Incorrect reading URL")
            check(original and original not in items and item not in items.values(), "Duplicate article")
            items[original] = item
        if "Sau →" not in listing:
            return items
    raise RuntimeError("Pagination limit")


def sample(get, post, sid, name):
    result = dict(source=name, id=sid, sync=[], counts=[])
    post(f"/sources/{sid}/follow", following="true")
    snapshots = []
    for _ in range(2):
        message = post("/sources/sync", id=sid)
        result["sync"].append("1 nguồn, 0 nguồn lỗi" in message)
        snapshots.append(stories(get, sid))
        result["counts"].append(len(snapshots[-1]))
    old, new = snapshots
    common = old.keys() & new.keys()
    result["common"] = len(common)
    result["stable"] = bool(common) and all(old[url] == new[url] for url in common)
    if new:
        url, item = next(iter(new.items()))
        article = get(f"/items/{item}/read?source={sid}", timeout=35)
        result["original"] = url in Tags(article).values("href")
        result["paragraphs"] = article.split('class="article-body"', 1)[1].split('</div>', 1)[0].count("<p")
        result["fallback"] = "Chỉ có thông tin từ RSS" in article
        result["excerpt"] = 'class="lead"' in article
        result["example_id"] = item
    result["pass"] = bool(all(result["sync"]) and result["stable"] and result.get("original")
                          and (result["paragraphs"] or result["fallback"]))
    return result


def main(jar):
    java, _, env = find_tools()
    env = {k:v for k,v in env.items() if not k.upper().startswith(("APP_", "SERVER_", "SPRING_"))}
    print(datetime.now(timezone.utc).isoformat(), jar.resolve(), hashlib.sha256(jar.read_bytes()).hexdigest(), flush=True)
    failed = []
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        shutil.copyfile(jar, work / "app.jar")
        with running_jar(java, env, work, "default", publisher_timeout=35) as (get, post):
            sources = catalog(get("/sources"))
            check(len(sources) == 7, "Catalog")
            for sid, name in sources:
                try:
                    result = sample(get, post, sid, name)
                except (OSError, LookupError, RuntimeError, AssertionError, StopIteration) as error:
                    result = dict(source=name, error=type(error).__name__, **{"pass": False})
                print(json.dumps(result, ensure_ascii=False), flush=True)
                if not result["pass"]:
                    failed.append(name)
    check(not failed, f"Unverified: {failed}")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
