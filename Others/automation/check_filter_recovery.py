"""Open only disposable CMD instances. No Google, keys or speech."""
import tempfile
from check_goal_windows import launch
from check_public_reading import check_reading
from playwright.sync_api import sync_playwright,expect

def save(page,include,exclude,scope):
    page.locator('#include').fill(include)
    page.locator('#exclude').fill(exclude)
    page.locator('[name=scope][value='+scope+']').check()
    page.get_by_role("button",name="Lưu và xem thử",exact=True).click()

def check(b,origin):
    p=b.new_page(java_script_enabled=False,viewport={"width":390,"height":820})
    p.set_default_timeout(12000)
    p.goto(origin+'/sources')
    for _ in range(2):
        p.locator('form:has([name=following][value=true]) button').first.click()
    p.locator('form[action="/sources/sync"] button').first.click()
    for _ in range(60):
        if p.locator("[data-sync-running=false]").count():break
        p.wait_for_timeout(250)
        p.reload()
    p.goto(origin+"/filters")
    save(p,"JavaScript","pubg","YOUTUBE")
    p.reload()
    expect(p.locator('[name=scope][value=YOUTUBE]')).to_be_checked()
    expect(p.locator('.stored-keyword')).to_have_count(2)
    p.goto(origin+"/")
    expect(p.locator('.story')).to_have_count(4)
    p.goto(origin+"/filters")
    save(p,"JavaScript","","RSS")
    p.goto(origin+"/")
    expect(p.locator('.story')).to_have_count(1)
    p.goto(origin+"/filters")
    save(p,"Java","","BOTH")
    p.goto(origin+"/")
    assert all("JavaScript" not in t for t in p.locator(".story .headline").all_inner_texts())
    assert p.locator('.story').count()
    p.goto(origin+"/filters")
    p.locator('.stored-keyword').first.click()
    p.goto(origin+"/")
    expect(p.locator('.story')).to_have_count(4)
    print("PASS demo noJS saved scope, RSS vs YouTube, Java vs JavaScript, remove rule")
    p.goto(origin+"/filters")
    p.context.clear_cookies()
    with p.expect_navigation() as nav:
        save(p,"nevercommitted","","RSS")
    expect(p).to_have_title("Yêu cầu bị từ chối · Góc Tin")
    expect(p.locator("main")).to_contain_text("thử lại")
    expect(p.locator("body")).not_to_contain_text("nevercommitted")
    expect(p.locator("form[method=post]")).to_have_count(0)
    assert nav.value.status==403
    p.locator("main a[href=\"/filters\"]").click()
    expect(p.locator('#include')).to_have_value("")
    print("PASS Vietnamese 403, link back, draft absent, saved rules unchanged")
    p.close()

with tempfile.TemporaryDirectory() as temp, sync_playwright() as pw:
    b=pw.chromium.launch(channel="msedge")
    with launch("CHAY_DEMO",temp) as origin:
        check(b,origin)
    with launch("CHAY_THUONG",temp) as origin:
        p=b.new_page(viewport={"width":390,"height":620})
        p.route("**/*",lambda r:r.continue_() if r.request.url.startswith(origin+"/") else r.abort())
        check_reading(p,origin)
    b.close()
