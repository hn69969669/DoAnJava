"""Optional Windows acceptance. Explicitly opt into an existing read-only connection."""
from pathlib import Path
import sys, os, time, hashlib, tempfile, subprocess, socket, json, urllib.request
from playwright.sync_api import sync_playwright, expect
from verification_environment import verification_env
from datetime import datetime, timezone

import re

if len(sys.argv) != 4 or sys.argv[3] != "--existing-readonly":
    raise SystemExit("Explicit --existing-readonly required with folder and temporary library name")
folder = Path(sys.argv[1]).resolve()
profile = sys.argv[2]
if not re.fullmatch(r"[a-z0-9][a-z0-9_-]{0,31}", profile):
    raise SystemExit("Invalid temporary profile")
jar = (folder / "target" if (folder / "pom.xml").exists() else folder) / "goc-tin-0.1.0-SNAPSHOT.jar"
if not jar.is_file():
    raise SystemExit("Missing launcher JAR")
vault = Path(os.environ["LOCALAPPDATA"]) / "GocTin" / "oauth" / "youtube-goctin.dpapi"
if not vault.is_file():
    raise SystemExit("No current Windows connection")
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
    # Only the application accesses its current Windows vault. Never export tokens to Python.
    env.update(APP_YOUTUBE_API_KEY_FILE=str(Path(tmp)/"unused-key"), APP_TRANSLATION_ENABLED="false",
               APP_YOUTUBE_PUBLIC_SYNC_ENABLED="false", APP_OPEN_BROWSER="false")
    print(datetime.now(timezone.utc).isoformat(), jar, hashlib.sha256(jar.read_bytes()).hexdigest(), flush=True)
    log = Path(tmp)/"app.log"
    writer = log.open("wb")
    proc = subprocess.Popen([str(Path(env["JAVA_HOME"])/"bin/java.exe"),"-jar",str(jar.relative_to(folder)),
        "--spring.profiles.active=personal","--server.address=127.0.0.1","--app.sync.scheduled-enabled=false"],
        cwd=folder,env=env,stdout=writer,stderr=subprocess.STDOUT)
    writer.close()
    del env
    try:
        local = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        for i in range(120):
            if proc.poll() is not None:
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
            reasons = ("Google không làm mới", "Không xác định được một kênh chủ", "Chưa xác minh được tài khoản",
                       "YouTube không cho đọc", "Không đọc được trọn", "YouTube đang giới hạn",
                       "Không thể cập nhật đăng ký", "Kết nối YouTube đã hết hạn", "Quyền đọc YouTube đã hết hạn",
                       "Google không trả", "Không đọc được phản hồi", "Google trả phản hồi", "Đã đổi kết nối")
            reason = next((label for label in reasons if info["message"].startswith(label)), "other")
            print("No clips. Status:", reason, flush=True)
            sys.exit(2)
        page.goto(origin+"/videos",wait_until="domcontentloaded")
        clip = page.locator(".clip").first
        expect(clip.locator("[value=save]")).to_be_visible()
        video = clip.get_attribute("data-clip-id")
        if not video or not re.fullmatch(r"[A-Za-z0-9_-]{11}", video):
            raise RuntimeError("Invalid clip")
        row = page.locator(f'[data-clip-id="{video}"]')
        row.locator("[value=save]").click()
        expect(row.locator("[value=remove]")).to_have_count(1)
        page.select_option("#clip-order", "later")
        expect(page.locator(".clip")).to_have_count(1)
        row.locator("[value=hide]").click()
        expect(row).to_have_count(0)
        page.select_option("#clip-order", "hidden")
        expect(row.locator("[value=remove]")).to_have_count(1)
        row.locator("[value=show]").click()
        expect(row).to_have_count(0)
        page.select_option("#clip-order", "for-you")
        expect(page.locator(".clip").first).to_be_visible()
        print("PASS later and hidden", flush=True)
        page.locator(".clip-cover").first.click()
        assert page.locator("dialog iframe").count()==1 and page.locator("dialog a.original").count()==1
        if page.locator(".clip").count() < 2:
            raise RuntimeError("Second clip not available to check next")
        assert not page.locator("dialog input[type=checkbox]").is_checked()
        before=page.locator("dialog iframe").get_attribute("src")
        page.wait_for_timeout(4500)
        page.locator("dialog .queue-controls button").nth(1).click()
        assert before != page.locator("dialog iframe").get_attribute("src")
        page.wait_for_timeout(4500)
        played = page.evaluate("Object.keys(localStorage).filter(k=>k.endsWith('.opened')).reduce((n,k)=>n+JSON.parse(localStorage[k]).length,0)")
        print("Total reported PLAYING",played,flush=True)
        page.keyboard.press("Escape")
        page.locator("dialog iframe").wait_for(state="detached")
        print("PASS next, fallback, autoplay default off and close",flush=True)
        if not played:
            raise RuntimeError("Playback not confirmed")
    except Exception as error:
        # Do not include private channel names or video IDs from Playwright locators.
        raise SystemExit("Private check incomplete: " + type(error).__name__) from None
    finally:
        proc.terminate()
        proc.wait(timeout=15)
        browser.close()
