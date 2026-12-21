"""Run a no-network idle-expiry and restart check with two separate demo contexts."""
import sys, tempfile, time
from datetime import datetime
from urllib.parse import urlparse
from check_goal_windows import launch
from check_session_windows import examine
from playwright.sync_api import sync_playwright, expect

def current(page, expected):
    expect(page.locator('[data-session-status=OPEN]')).to_have_count(1)
    expect(page.locator("progress")).to_have_attribute("value","1")
    expect(page.locator(".session-current")).to_have_attribute("data-current-id",expected)

def expires(page,origin,item):
    with page.expect_navigation() as response:
        page.locator('.session-current [name=action][value=READ]').click()
    assert response.value.status==403,response.value.status
    expect(page).to_have_title("Yêu cầu bị từ chối · Góc Tin")
    page.locator("main a[href='/sessions']").click()
    current(page,item)
    print("PASS", datetime.now().isoformat(timespec="seconds"),"expired POST refused, opened 1/4 from 403",flush=True)

def main():
    if len(sys.argv) != 2:
        raise SystemExit("Pass a local ISO end time 40 minutes to 4 hours from now")
    end = datetime.fromisoformat(sys.argv[1]).timestamp()
    assert 2400 < end-time.time() <= 14400
    with tempfile.TemporaryDirectory() as temp, sync_playwright() as pw:
        browser=pw.chromium.launch(channel="msedge")
        reader=browser.new_page(viewport={"width":768,"height":780})
        plain=browser.new_page(java_script_enabled=False,viewport={"width":320,"height":740})
        with launch("CHAY_DEMO",temp) as origin:
            for p in (reader,plain):
                p.route('**/*',lambda r:r.continue_() if r.request.url.startswith(origin+'/') else r.abort())
            ids=examine(origin, reader, plain)
            plain.goto(origin+"/sessions")
            reader.goto(origin+"/sessions")
            for p in (reader,plain):current(p,ids[1])
            now=time.time()
            print("IDLE",datetime.now().isoformat(timespec="seconds"),"until",sys.argv[1], flush=True)
            while time.time()<now+2100:time.sleep(min(30,max(0,now+2100-time.time())))
            expires(plain,origin,ids[1])
            while time.time()<end:time.sleep(min(60,max(0,end-time.time())))
            print("Elapsed seconds",round(time.time()-now),flush=True)
            expires(reader,origin,ids[1])
            for p in (reader,plain):p.goto("about:blank")
        with launch("CHAY_DEMO",temp,urlparse(origin).port) as reopened:
            assert reopened==origin
            for p in (reader,plain):
                p.goto(origin+'/sessions')
                current(p,ids[1])
            reader.goto(origin+'/lich-su')
            expect(reader.locator('.history-row').first).to_be_visible()
            plain.goto(origin+'/saved')
            expect(plain.locator('.story')).to_have_count(1)
            print("PASS restart, same next item, history and saved list",flush=True)
        browser.close()
if __name__=="__main__":main()
