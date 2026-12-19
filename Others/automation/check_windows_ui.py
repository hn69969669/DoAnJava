"""Manual acceptance on Windows with Python Playwright, Edge and disposable H2."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import tempfile, sys, os, socket, subprocess, time
from verify import verification_env

folder = Path(sys.argv[1]).resolve()
with tempfile.TemporaryDirectory() as temp, sync_playwright() as playwright:
    browser = playwright.chromium.launch(channel="msedge", headless=True)
    context = browser.new_context()
    page = context.new_page()
    page.set_default_timeout(6000)
    errors = []
    opened = False
    page.on("pageerror", lambda exc: errors.append(str(exc)))
    with socket.socket() as sock:
        sock.bind(("127.0.0.1",0))
        port = sock.getsockname()[1]
    origin = f"http://127.0.0.1:{port}"
    env = verification_env(os.environ)
    for key in list(env):
        if key.upper().startswith(("SPRING_", "SERVER_", "APP_")):
            del env[key]
    env.update(APP_DATA_ROOT=temp, SERVER_PORT=str(port), LOCALAPPDATA=temp,
               APP_OPEN_BROWSER="false", APP_YOUTUBE_API_KEY_FILE=str(Path(temp)/"ui-test-key"),
               APP_SYNC_SCHEDULED_ENABLED="false", APP_YOUTUBE_PUBLIC_SYNC_ENABLED="false")
    for mode, script in [("demo","CHAY_DEMO"), ("normal","CHAY_THUONG"), ("personal","MO_GOC_TIN_CA_NHAN"), ("portable","chay-goc-tin"), ("demo","CHAY_DEMO")]:
        log = Path(temp)/"launch.log"
        with log.open("wb") as output:
            proc = subprocess.Popen(["cmd.exe","/d","/c",script+".cmd"],cwd=folder,env=env,stdin=subprocess.DEVNULL,
                stdout=output,stderr=subprocess.STDOUT, creationflags=subprocess.CREATE_NO_WINDOW)
        try:
            for _ in range(300):
                data = log.read_text(errors="replace")
                if "Started GocTinApplication" in data:
                    break
                if proc.poll() is not None:
                    raise RuntimeError(data[-400:])
                time.sleep(.4)
            else:
                raise RuntimeError("Startup timeout")
            time.sleep(1)
            page.goto(origin+"/sources")
            key = page.locator("header").get_attribute("data-library-storage")
            library = "youtube-ca-nhan" if mode == "personal" else "mac-dinh"
            if mode == "portable":
                assert key == "goctin."
                assert (Path(temp)/"GocTin-Portable/normal/data/goc-tin.mv.db").exists()
                print("PASS portable data path", flush=True)
                continue
            assert key == "goctin.v2."+mode+"."+library+".",key
            print(script, key, flush=True)
            if mode != "demo":
                assert page.evaluate("document.documentElement.style.fontSize") == "16px"
                assert page.locator("[data-source-id]").count() == 7
                page.goto(origin)
                assert page.locator("#home-setup").is_visible()
                page.locator("#home-setup [data-open-appearance]").click()
                page.locator("#goc-appearance-dark").check()
                page.keyboard.press("Escape")
                page.reload()
                assert page.locator("html").get_attribute("data-goc-theme") == "dark"
                assert page.locator("#home-setup").is_hidden()
                page.locator("#open-setup").click()
                page.locator("#home-setup a[href$='youtube-credentials']").click()
                page.wait_for_selector("#youtube-api-key")
                assert page.locator("#youtube-api-key").get_attribute("type") == "password"
                assert not page.locator("#youtube-api-key").input_value()
                sample = "offline-test-key-not-real-2026"
                page.locator("#youtube-api-key").fill(sample)
                page.locator("form[action='/videos/api-key'] button").click()
                page.wait_for_selector("form[action='/videos/api-key/remove']")
                assert (Path(temp)/"ui-test-key").exists()
                assert sample not in page.content() and sample not in page.url
                page.locator("form[action='/videos/api-key/remove'] button").click()
                page.get_by_text("Đã xóa khóa API YouTube khỏi máy này.").wait_for()
                assert not (Path(temp)/"ui-test-key").exists()
                print("PASS first visit, dark theme persistence, API save/remove", flush=True)
                continue
            if opened:
                assert page.evaluate("document.documentElement.style.fontSize") == "22px"
                page.goto(origin+"/sessions")
                assert page.locator("[data-session-status=OPEN]").count()==1
                print("Restart OK")
                continue
            opened = True
            busy = subprocess.run(["cmd.exe","/d","/c","CHAY_THUONG.cmd"],cwd=folder,env=env,
                stdin=subprocess.DEVNULL,capture_output=True,timeout=12,creationflags=subprocess.CREATE_NO_WINDOW)
            assert busy.returncode and b"cong dang ban" in busy.stdout
            print("PASS busy port refused", flush=True)
            page.locator('form[action$="/follow"] button').first.click()
            page.locator('form[action$="/follow"] button').last.click()
            page.locator('form[action="/sources/sync"] button').first.click()
            page.wait_for_selector('[data-sync-running=false]',state="attached",timeout=20000)
            page.goto(origin)
            assert page.locator("[data-item-id]").count()==4
            page.locator("#type-settings").click()
            page.locator("dialog select").last.select_option("22")
            page.keyboard.press("Escape")
            for width in (320,390,768,1280):
                page.set_viewport_size(dict(width=width,height=850))
                for path in ("/","/sessions","/sources","/videos","/backup","/filters","/saved","/archive","/lich-su","/huong-dan"):
                    page.goto(origin+path)
                    for layout in (["both","read","watch"] if path=="/" else [None]):
                        if layout: page.locator("[data-mode="+layout+"]").click()
                        if page.evaluate("document.documentElement.scrollWidth")>width:
                            errors.append((width,path,layout))
                            print("Overflow",width,path,layout,page.evaluate("[...document.querySelectorAll('body *')].filter(e=>e.getBoundingClientRect().right>innerWidth && e.clientWidth>=30).map(e=>e.tagName+'.'+e.className).slice(0,6)"),flush=True)
            print("Checked 10 pages and 3 layouts at 22px x 320/390/768/1280", flush=True)
            page.goto(origin)
            page.locator("[data-mode=both]").click()
            first = page.locator(".story h3 button").first
            first.click()
            page.keyboard.press("Escape")
            page.wait_for_function("document.activeElement.matches('.story h3 button')")
            page.goto(origin+"/sessions")
            page.locator("#include").fill("")
            page.locator("#keywords button").get_by_text("JavaScript",exact=True).click()
            assert page.locator("#include").input_value()=="JavaScript"
            page.locator("[data-size='10']").click()
            page.locator("[name=preview]").click()
            page.wait_for_selector("[data-preview-id]")
            assert page.locator("[data-preview-id]").count()==1
            page.get_by_role("button", name="Bắt đầu phiên").click()
            page.wait_for_selector("[data-session-status=OPEN]")
        finally:
            if proc.poll() is None:
                subprocess.run(["taskkill","/PID",str(proc.pid),"/T","/F"],stdout=subprocess.DEVNULL,check=True)
                proc.wait()
    browser.close()
    assert not errors, errors
    print("PASS launch modes, session, Escape, font isolation")
