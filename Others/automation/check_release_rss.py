"""Optional release check. Reads public RSS and one article from each publisher."""
from pathlib import Path
from verify import find_tools, running_jar, Tags, check
import json, tempfile, shutil, re, sys, hashlib, html
from datetime import datetime, timezone

jar = Path(sys.argv[1])
java, _, env = find_tools()
for key in list(env):
    if key.upper().startswith(("APP_", "SERVER_", "SPRING_")):
        del env[key]
print(datetime.now(timezone.utc).isoformat(), hashlib.sha256(jar.read_bytes()).hexdigest(), flush=True)
with tempfile.TemporaryDirectory() as tmp:
    work = Path(tmp)
    shutil.copyfile(jar, work / "app.jar")
    with running_jar(java, env, work, "default", publisher_timeout=30) as (get,post):
        sources = Tags(get("/sources")).values("data-source-id")
        check(len(sources)==7, "Catalog")
        for sid in sources:
            post(f"/sources/{sid}/follow", following="true")
            result = post("/sources/sync", id=sid)
            page = get(f"/?source={sid}")
            ids = Tags(page).values("data-item-id")
            if not ids:
                print(sid, "UNVERIFIED", re.findall(r'<p>([^<>]{1,160})</p>',result)[-5:],flush=True)
                continue
            story = page.split('data-item-id="'+ids[0]+'"')[1].split("</article>")[0]
            def field(pattern):
                found = re.search(pattern,story,re.S)
                return html.unescape(found.group(1)).strip() if found else ""
            try:
                body = json.loads(get("/items/"+ids[0]+"/body",timeout=30))
            except OSError:
                body = []
            print(json.dumps(dict(source=sid, count=len(ids), success="1 nguồn, 0 nguồn lỗi" in result,
                title=field(r'<h3>.*?data-read[^>]*>([^<]+)'), date=field(r'datetime="([^"]+)"'),
                url=field(r'class="original"[^>]*href="([^"]+)"'), excerpt_chars=len(field(r'class="story__excerpt"[^>]*>([^<]*)')),
                paragraphs=sum(block["kind"]=="p" for block in body)),ensure_ascii=False),flush=True)
