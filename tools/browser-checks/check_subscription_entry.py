"""Offline UI acceptance using the checkout CMDs and a new Windows vault location per run."""
from pathlib import Path
from tempfile import TemporaryDirectory

from playwright.sync_api import sync_playwright, expect
from check_goal_windows import launch


def check(browser, script):
    demo = script == "CHAY_DEMO"
    with TemporaryDirectory() as temp, launch(script, temp, empty_vault=True) as origin:
        for js in [False, True]:
            page = browser.new_page(java_script_enabled=js, viewport={"width": 390, "height": 840})
            page.route("**/*", lambda r: r.continue_() if r.request.url.startswith(origin + "/") else r.abort())
            page.goto(origin + "/sources")
            expect(page.locator("[data-source-id]")).to_have_count(2 if demo else 7)
            for path in ("/", "/huong-dan", "/videos?page=1"):
                response = page.goto(origin + path)
                assert response.status == 200
                if not demo:
                    expect(page.locator("#manage-channels, #youtube-url, #video-library, [name=apiKey]")).to_have_count(0)
                    assert all(label not in page.content() for label in ("Channel ID", "API key", "/videos/sync"))
                    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
            if demo:
                expect(page.locator("#youtube-personal")).to_have_count(0)
                page.locator("form[action='/videos/sync'] button").first.click()
                expect(page.locator("article[data-video-id]")).to_have_count(2)
            else:
                expect(page.locator("#desktop-client")).to_be_visible()
                expect(page.locator("label[for=desktop-client]")).to_contain_text("Cấu hình ứng dụng lần đầu")
                expect(page.locator("#discover")).to_have_count(0)
                token = page.locator("[name=_csrf]").first.get_attribute("value")
                for route in ("sync", "remove", "api-key", "api-key/remove"):
                    res = page.request.post(origin + "/videos/" + route, form={"_csrf": token}, max_redirects=0)
                    assert res.status == 404, (route, res.status)
            print("PASS", script, "JS" if js else "noJS", flush=True)
            page.close()
        assert not (Path(temp) / "test-key").exists()
        assert not list(Path(temp).rglob("*.dpapi"))


if __name__ == "__main__":
    with sync_playwright() as pw:
        browser = pw.chromium.launch(channel="msedge")
        print("Edge", browser.version, flush=True)
        for name in ("CHAY_THUONG", "MO_GOC_TIN_CA_NHAN", "CHAY_DEMO"):
            check(browser, name)
        browser.close()
