"""Windows, JDK 21 and Playwright. Launch existing CMDs with disposable user data."""
from playwright.sync_api import sync_playwright, expect
from pathlib import Path
import tempfile,subprocess,os,socket,time,sys,hashlib
from verification_environment import verification_env
from contextlib import contextmanager
@contextmanager
def launch(script, temp, port=None, *, existing_readonly=False, translation_port=None, empty_vault=False):
    env=verification_env(os.environ)
    for k in list(env):
        if k.upper().startswith(('APP_','SPRING_','SERVER_','GOCTIN_TRANSLATION_')): del env[k]
    with socket.socket() as s:
        s.bind(('127.0.0.1', port or 0))
        port=s.getsockname()[1]
    env.update(APP_TRANSLATION_ENABLED="false",APP_DATA_ROOT=temp,LOCALAPPDATA=temp,APP_OPEN_BROWSER='false',APP_SYNC_SCHEDULED_ENABLED='false',APP_YOUTUBE_PUBLIC_SYNC_ENABLED='false',APP_YOUTUBE_API_KEY_FILE=str(Path(temp)/'test-key'),SERVER_PORT=str(port))
    if empty_vault:
        if existing_readonly or translation_port is not None or (Path(temp)/"GocTin").exists():
            raise ValueError("Expected a fresh temporary Windows profile")
        # Use the launcher defaults with a fresh LOCALAPPDATA and no inherited Google settings.
        env.pop("GOCTIN_YOUTUBE_SYNC_ENABLED", None)
        env.pop("APP_YOUTUBE_PUBLIC_SYNC_ENABLED", None)
    if translation_port is not None:
        if existing_readonly or script != "CHAY_THUONG" or not 1 <= translation_port <= 65535:
            raise ValueError("Expected an isolated local translation check")
        env.update(APP_TRANSLATION_ENABLED="true", APP_TRANSLATION_PROVIDER="libretranslate",
                   APP_TRANSLATION_URL=f"http://127.0.0.1:{translation_port}/translate")
    if existing_readonly:
        if script not in ("CHAY_THUONG", "MO_GOC_TIN_CA_NHAN"):
            raise ValueError("Read-only connection unavailable for this launcher")
        env.update(LOCALAPPDATA=os.environ["LOCALAPPDATA"], GOCTIN_YOUTUBE_SYNC_ENABLED="true")
    log=Path(temp)/'boot.log'
    jar=Path('goc-tin-0.1.0-SNAPSHOT.jar')
    if Path('pom.xml').exists():
        jar=Path('target')/jar
    print(script,jar.resolve(),hashlib.sha256(jar.read_bytes()).hexdigest(),flush=True)
    with log.open('wb') as out:
        p=subprocess.Popen(['cmd.exe','/d','/c',script+'.cmd'],env=env,stdin=subprocess.DEVNULL,stdout=out,stderr=subprocess.STDOUT,creationflags=subprocess.CREATE_NO_WINDOW)
    try:
        for i in range(500):
            if 'Started GocTinApplication' in log.read_text(errors='ignore'): break
            if p.poll()!=None: raise Exception(log.read_text(errors='ignore')[-500:])
            time.sleep(.4)
        else: raise Exception('timeout')
        time.sleep(1)
        yield 'http://127.0.0.1:'+str(port)
    finally:
        if p.poll()==None:
            subprocess.run(['taskkill','/PID',str(p.pid),'/T','/F'],stdout=subprocess.DEVNULL,check=True)
            p.wait()
        # taskkill can return before the JVM releases inherited output handles on Windows.
        # Only rename this launcher's temporary log. Surface a persistent lock as an error.
        for attempt in range(60):
            try:
                log.replace(log.with_name("closed.log"))
                break
            except PermissionError as exc:
                if getattr(exc, "winerror", None) != 32 or attempt == 59:
                    raise
                time.sleep(.2)


def scenario(browser, origin, mode, js, reverse, failures):
    page=browser.new_page(java_script_enabled=js, viewport=dict(width=1280,height=900))
    page.set_default_timeout(12000)
    page.on('pageerror',lambda e:failures.append(str(e)))
    page.route("**/*",lambda route:route.continue_() if route.request.url.startswith(origin + "/") else route.abort())
    page.goto(origin+'/sources')
    assert page.locator('[data-source-id]').count()==(2 if mode=='demo' else 7)
    if mode=='demo' and page.locator('[name=following][value=true]').count():
        for _ in range(2):
            page.locator('form[action$="/follow"]:has([name=following][value=true]) button').first.click()
        page.locator('form[action="/sources/sync"] button').first.click()
        for _ in range(40):
            if page.locator('[data-sync-running=false]').count(): break
            time.sleep(.2)
            page.reload()
        page.goto(origin+'/videos')
        page.locator('form[action="/videos/sync"] button').first.click()
        expect(page.locator('article[data-video-id]')).to_have_count(2)
    paths=['/','/sessions','/sources','/videos','/backup','/filters','/saved','/archive','/lich-su','/huong-dan']
    page.goto(origin+'/')
    if mode=='demo':
        assert page.locator('.story').count()==4
        href=page.locator('.story .headline').first.get_attribute("href")
        assert href and "/read" in href, "Tiêu đề phải có đường dẫn đọc khi tắt JS"
        paths.extend([href,'/archive?q=java','/?q=Java'])
    if js:
        page.locator('#type-settings').click()
        page.locator('dialog select').last.select_option('22')
        page.keyboard.press('Escape')
        page.locator('header [data-open-appearance]').first.click()
        page.locator('#goc-appearance-dark').check()
        page.keyboard.press('Escape')
    widths=[320,390,768,1280]
    for path in (paths[::-1] if reverse else paths):
        response=page.goto(origin+path)
        if response.status != 200:failures.append((mode,js,path,response.status))
        if js:
            assert page.locator('html').get_attribute('data-goc-theme')=='dark'
            assert page.evaluate('document.documentElement.style.fontSize')=='22px'
        else:
            visible = page.locator('#type-settings:visible, [data-size]:visible, .modes:visible, .link-tool:visible, [data-watch].video-cover__link:visible')
            if visible.count(): failures.append((mode,js,path,"JS controls without JS"))
        bad=page.locator('form[method=post]:not(:has(input[name=_csrf]))').count()
        if bad: failures.append((mode,js,path,'no CSRF',bad))
        for width in (widths[::-1] if reverse else widths):
            page.set_viewport_size(dict(width=width,height=850))
            for layout in (['read','watch','both'] if js and path=='/' else [None]):
                if layout:page.locator('[data-mode='+layout+']').click()
                if page.evaluate('document.documentElement.scrollWidth')>width:
                    failures.append((mode,js,path,width,layout,'overflow'))
    page.goto(origin + "/")
    page.keyboard.press('Tab')
    assert page.locator(':focus').count()
    if mode=='demo':
        page.goto(origin+'/?q=Java')
        page.locator('.story .headline').first.focus()
        page.keyboard.press('Enter')
        if js:
            page.wait_for_selector('#viewer[open] .article-body p:not(.notice)')
            page.keyboard.press('Escape')
            assert page.locator('.story .headline').first.evaluate('e=>e===document.activeElement')
            page.goto(origin+'/lich-su')
            page.locator('.history-row button').first.click()
            page.wait_for_selector('#viewer[open] .article-body p:not(.notice)')
            page.keyboard.press('Escape')
        else:
            page.wait_for_url('**/read?**')
            assert page.locator('.article-body p').count()
            page.locator('main a.text-link').click()
            page.wait_for_url('**/*q=Java*')
            page.goto(origin+'/lich-su')
            assert page.locator('#history-fallback').is_visible()
        if reverse:
            page.goto(origin + '/?q=Java')
            first = page.locator('.story').first
            choice = first.locator('form:has([name=field][value=saved]) button')
            first_id = first.get_attribute('data-item-id')
            was_saved = 'Bỏ lưu' in choice.inner_text()
            choice.click()
            page.wait_for_url('**/*q=Java*')
            expect(choice).to_have_text('Để đọc sau' if was_saved else 'Bỏ lưu')
            page.goto(origin + '/saved')
            expect(page.locator(f'[data-item-id="{first_id}"]')).to_have_count(0 if was_saved else 1)
            print("PASS alternate path search, toggle, saved list",flush=True)
    print(mode, "JS" if js else "noJS", len(paths), "routes x 4 widths",len(failures),"errors so far",flush=True)
    page.close()


def main():
    reverse='--second' in sys.argv
    modes=[('demo','CHAY_DEMO'),('normal','CHAY_THUONG'),('personal','MO_GOC_TIN_CA_NHAN')]
    failures=[]
    with tempfile.TemporaryDirectory() as temp,sync_playwright() as pw:
        browser=pw.chromium.launch(**({'executable_path':os.environ['CHROME_TEST_EXE']} if reverse else {'channel':'msedge'}))
        print("Browser",browser.version)
        for mode,script in (modes[::-1] if reverse else modes):
            with launch(script,temp) as origin:
                for js in ([True,False] if reverse else [False,True]):
                    scenario(browser,origin,mode,js,reverse,failures)
        browser.close()
    assert not failures, failures
    print('PASS isolated profiles, route/CSRF/layout matrix, keyboard and history')


if __name__=='__main__':
    main()
