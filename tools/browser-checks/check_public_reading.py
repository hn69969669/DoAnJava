"""Optional public RSS check. Run from checkout. No credential or online translation."""
from check_goal_windows import launch
from playwright.sync_api import sync_playwright, expect
import tempfile
import time
import sys
import os


def sync(page, origin, publisher):
    page.goto(origin + "/sources")
    card = page.locator("[data-source-id]").filter(has_text=publisher)
    sid = card.get_attribute("data-source-id")
    for path, params in [(f"/sources/{sid}/follow", {"following":"true"}), ("/sources/sync", {"id":sid})]:
        token = page.locator("[name=_csrf]").first.get_attribute("value")
        response = page.request.post(origin + path, form=dict(params, _csrf=token), timeout=35000)
        assert response.ok
    assert "1 nguồn, 0 nguồn lỗi" in response.text()
    page.goto(origin + "/?source=" + sid)


def check_reading(page, origin):
    sync(page, origin, "VnExpress")
    article = page.locator(".story .headline").first
    page.route("**/items/*/body", lambda route: route.abort(), times=1)
    article.click()
    dialog = page.locator("#viewer")
    expect(dialog.locator(".original")).to_have_count(1)
    retry = dialog.get_by_role("button", name="Thử lại")
    expect(retry).to_be_visible()
    retry.click()
    expect(dialog.locator(".article-body p:not(.notice)").first).to_be_visible(timeout=30000)
    dialog.hover()
    page.mouse.wheel(0, 270)
    page.wait_for_function("document.querySelector('#viewer').scrollTop > 10")
    page.wait_for_timeout(550)
    page.keyboard.press("Escape")
    page.goto(origin + "/lich-su")
    page.reload()
    page.locator(".history-row button").first.click()
    page.wait_for_function("document.querySelector('#viewer').scrollTop > 10", timeout=30000)
    page.keyboard.press("Escape")
    print("PASS VnExpress, aborted request, original, retry, scroll after history reload", flush=True)


def check_languages(page, origin):
    sync(page, origin, "NASA")
    page.locator(".story .headline").first.click()
    dialog = page.locator("#viewer")
    dialog.get_by_role("button", name="Song ngữ", exact=True).click()
    expect(dialog).to_contain_text("chưa được cấu hình")
    expect(dialog.locator("a.original")).to_be_visible()
    voices = page.evaluate("speechSynthesis.getVoices().filter(v=>v.localService && /^en[-_]/i.test(v.lang)).length")
    print("PASS NASA, translation disabled, original link. Local English voices", voices, flush=True)
    if voices:
        dialog.get_by_role("button", name="Nghe tiếng Anh").click()
        page.wait_for_timeout(2000)
        print("Web Speech speaking", page.evaluate("speechSynthesis.speaking"), flush=True)
    page.keyboard.press("Escape")
    page.add_init_script("Object.defineProperty(window.speechSynthesis, 'getVoices', {value:()=>[]})")
    page.reload()
    page.locator(".story .headline").first.click()
    dialog.get_by_role("button", name="Nghe tiếng Anh").click()
    expect(dialog).to_contain_text("Không tìm thấy giọng tiếng Anh")
    print("PASS simulated no voice", flush=True)


def check_subscriptions_only(page, origin):
    page.goto(origin + "/videos")
    expect(page.locator("#youtube-personal")).to_be_visible()
    expect(page.locator("#youtube-url, #manage-channels, #youtube-api-key")).to_have_count(0)
    print("PASS subscriptions only, no arbitrary link input", flush=True)


def main():
    options = {"executable_path": os.environ["CHROME_TEST_EXE"]} if "--chrome" in sys.argv else {"channel":"msedge"}
    with tempfile.TemporaryDirectory() as temp, launch("CHAY_THUONG", temp) as origin, sync_playwright() as pw:
        browser = pw.chromium.launch(**options)
        print(browser.version, flush=True)
        page = browser.new_page(viewport={"width":390,"height":620})
        page.set_default_timeout(15000)
        page.route("**/*",lambda route:route.continue_() if route.request.url.startswith(origin + "/") else route.abort())
        failures = []
        for check in (check_subscriptions_only, check_languages, check_reading):
            try:
                check(page, origin)
            except Exception as exc:
                print(check.__name__, type(exc).__name__, str(exc)[:190], flush=True)
                failures.append(check.__name__)
        browser.close()
        assert not failures, failures


if __name__ == "__main__":
    main()
