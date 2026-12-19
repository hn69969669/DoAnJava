"""Optional Windows acceptance. Explicitly opt into an existing read-only connection."""
from pathlib import Path
import sys, os, time, hashlib, tempfile, subprocess, socket, json, urllib.request
from playwright.sync_api import sync_playwright
from verify import verification_env
from datetime import datetime, timezone

folder = Path(sys.argv[1]).resolve()
sys.path.insert(0, str(folder/"Others/cong-cu"))
import youtube_oauth_local as oauth
profile = oauth.validated_profile(sys.argv[2])
assert "--existing-readonly" in sys.argv[3:]
vault = Path(os.environ["LOCALAPPDATA"])/"GocTin"/"oauth"/(profile+".dpapi")
assert vault.is_file()
with tempfile.TemporaryDirectory() as tmp, sync_playwright() as playwright:
    with socket.socket() as sock:
        sock.bind(("127.0.0.1",0))
        port = sock.getsockname()[1]
    origin = f"http://127.0.0.1:{port}"
    browser = playwright.chromium.launch(channel="msedge",headless=True)
    page = browser.new_page()
    page.set_default_timeout(8000)
    env = verification_env(os.environ)
    env = {k:v for k,v in env.items() if not k.upper().startswith(("APP_","SPRING_","SERVER_","GOCTIN_"))}
    env.update(APP_DATA_ROOT=tmp,SERVER_PORT=str(port),APP_LIBRARY=profile,GOCTIN_YOUTUBE_SYNC_ENABLED="true")
    values = json.loads(oauth.dpapi(vault.read_bytes(),decrypt=True))
    for field in ("client_id","client_secret","refresh_token"):
        env["GOCTIN_YOUTUBE_OAUTH_"+field.upper()] = values[field]
    del values
    print(datetime.now(timezone.utc).isoformat(),hashlib.sha256(oauth.JAR.read_bytes()).hexdigest(),flush=True)
    log = Path(tmp)/"app.log"
    writer = log.open("wb")
    proc = subprocess.Popen([str(Path(env["JAVA_HOME"])/"bin/java.exe"),"-jar",oauth.JAR.name,
        "--spring.profiles.active=personal","--server.address=127.0.0.1","--app.sync.scheduled-enabled=false"],
        cwd=folder,env=env,stdout=writer,stderr=subprocess.STDOUT)
    writer.close()
    del env
    try:
        local = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        for i in range(120):
            if proc.poll() is not None:
                import re
                data = log.read_text(errors="replace")
                print("Diagnostic",proc.returncode,re.findall(r"(?:Caused by: |^)([a-zA-Z0-9.$]+(?:Exception|Error))",data,re.M)[-8:],
                      [word for word in ["Port", "Cannot", "Invalid", "profile", "GOCTIN", "LocalLibrary", "JAR", "Unable", "Unrecognized", "Hikari","address","NoClassDefFoundError","Error:","Could not"] if word in data],flush=True)
                raise RuntimeError("Launch failed")
            time.sleep(1)
            try:
                with local.open(origin+"/videos/discover",timeout=4) as res:
                    info = json.load(res)
            except OSError: continue
            if not info["loading"] and i>=3: break
        else: raise RuntimeError("Timeout")
        print({key:info.get(key) for key in ("channels","processed","withVideos","pending","loading")},flush=True)
        print("Unique clips",len(set(c["id"] for c in info["clips"])),flush=True)
        if not info["clips"]:
            print("No clips. Revoked:", "hết hạn" in info["message"], "API error:",bool(info["message"]),flush=True)
            sys.exit(2)
        page.goto(origin+"/videos",wait_until="domcontentloaded")
        page.locator(".clip-cover").first.wait_for()
        page.locator(".clip .actions button").first.click()
        page.select_option("#clip-order","later")
        assert page.locator(".clip").count()==1
        page.locator(".clip .actions button").last.click()
        page.select_option("#clip-order","hidden")
        assert page.locator(".clip").count()==1
        page.locator(".clip .actions button").last.click()
        page.select_option("#clip-order","for-you")
        print("PASS later and hidden",flush=True)
        page.locator(".clip-cover").first.click()
        assert page.locator("dialog iframe").count()==1 and page.locator("dialog a.original").count()==1
        assert not page.locator("dialog input[type=checkbox]").is_checked()
        before=page.locator("dialog iframe").get_attribute("src")
        page.wait_for_timeout(4500)
        print("First player reported PLAYING",page.evaluate("Object.keys(localStorage).some(k=>k.endsWith('.opened') && JSON.parse(localStorage[k]).length>0)"),flush=True)
        page.locator("dialog .queue-controls button").nth(1).click()
        assert before != page.locator("dialog iframe").get_attribute("src")
        page.wait_for_timeout(4500)
        print("Total reported PLAYING",page.evaluate("Object.keys(localStorage).filter(k=>k.endsWith('.opened')).reduce((n,k)=>n+JSON.parse(localStorage[k]).length,0)"),flush=True)
        page.keyboard.press("Escape")
        page.locator("dialog iframe").wait_for(state="detached")
        print("PASS next, fallback, autoplay default off and close",flush=True)
    finally:
        proc.terminate()
        proc.wait(timeout=15)
        browser.close()
