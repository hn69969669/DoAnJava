"""Check the release with synthetic data, including rollback to an older local JAR."""
from verify import find_tools, running_jar, Tags, check, verification_env
from benchmark_latency import seed
import hashlib, json, sys, tempfile, shutil, subprocess, urllib.error
from pathlib import Path
from zipfile import ZipFile

current, old = map(Path, sys.argv[1:])
java, _, env = find_tools()
env = verification_env(env)
env = {k:v for k,v in env.items() if not k.upper().startswith(("SPRING_", "SERVER_", "APP_"))}
with tempfile.TemporaryDirectory() as folder:
    root = Path(folder)
    for label, jar in [("legacy",old),("current",current)]:
        work = root/label
        work.mkdir()
        shutil.copyfile(jar, work/"app.jar")
        print(label, hashlib.sha256(jar.read_bytes()).hexdigest(),flush=True)
    legacy = root/"legacy"
    work = root/"current"
    with running_jar(java,env,legacy,"demo") as (get,post):
        articles = Tags(post("/sources/start")).values("data-item-id")
        check(len(articles)==4,"Legacy demo")
        post("/filters", include="JavaScript",exclude="")
    with ZipFile(current) as jar:
        h2, = [name for name in jar.namelist() if name.startswith("BOOT-INF/lib/h2-") and name.endswith(".jar")]
        (work/"h2.jar").write_bytes(jar.read(h2))
    catalog = [dict(key="bench-0",publisher="Fixture",label="Test",url="https://example.invalid/test")]
    settings = dict(env, SPRING_APPLICATION_JSON=json.dumps(dict(app=dict(catalog=dict(rss=catalog)))))
    with running_jar(java, settings, work, "default") as (get,post):
        sid, = Tags(get("/sources")).values("data-source-id")
        post(f"/sources/{sid}/follow", following="true")
    seed(java,settings,work,0,25)
    with running_jar(java, settings, work, "default") as (get,post):
        try:
            get("/sessions",dict(size=6))
            raise AssertionError("Missing CSRF accepted")
        except urllib.error.HTTPError as exc:
            check(exc.code==403, "Expected HTTP 403")
        post("/filters",include="không khớp",exclude="")
        custom = dict(size=6,sources=sid,include="",exclude="")
        preview = Tags(post("/sessions",preview="true",**custom)).values("data-preview-id")
        check(len(preview)==6,"Preview")
        opened = Tags(post("/sessions",**custom))
        session, = opened.values("data-session-id")
        check(opened.values("data-current-id")==preview[:1],"First")
        for pos in (0,0,1):
            post(f"/sessions/{session}/action",position=pos,action="READ")
        post(f"/sources/{sid}/follow", following="false")
        check(not Tags(get("/")).values("data-item-id"),"Feed still visible")
        check(Tags(get("/archive?q=pho+bien")).values("data-item-id")[:6]==preview,"Archive")
    with running_jar(java, settings, work, "default") as (get,post):
        page = get("/sessions")
        check("2/6" in page and Tags(page).values("data-current-id")==preview[2:3],"Resume")
        print("PASS CSRF, repeat action, archive and 2/6 on restart",preview,flush=True)
    with running_jar(java,env,legacy,"demo") as (get,post):
        check(len(Tags(get("/")).values("data-item-id"))==1 and "JavaScript" in get("/"),"Rollback")
        print("PASS legacy demo reopened on separate H2",flush=True)
    unknown = work/"isolated/demo/library-conflict"
    unknown.mkdir(parents=True)
    (unknown/"goctin.mv.db").write_bytes(b"legacy")
    for opts in [["--spring.profiles.active=demo,personal"],["--spring.profiles.active=demo","--app.library=conflict"]]:
        result = subprocess.run([java,"-jar","app.jar","--app.data-root=./isolated",*opts],cwd=work,
                                env=env,capture_output=True,timeout=40)
        check(result.returncode and b"LocalLibrary.initialize" in result.stdout+result.stderr,"Unsafe config")
    check((unknown/"goctin.mv.db").read_bytes()==b"legacy","Unknown DB changed")
    print("PASS conflicts refused before touching unknown library")
