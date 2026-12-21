"""Opt-in Windows check with real read-only subscriptions, public RSS and invalid local input."""
import sys
import tempfile
from pathlib import Path

from playwright.sync_api import sync_playwright, expect

from check_goal_windows import launch
from check_public_reading import sync
from check_subscription_profiles import subscriptions, temporary_page


def main():
    if sys.argv[1:] != ["--existing-readonly"]:
        raise SystemExit("Requires approved read-only access and --existing-readonly")
    with tempfile.TemporaryDirectory() as root, sync_playwright() as pw:
        # Invalid syntax, never a provider credential. Public scheduling stays off.
        Path(root, "test-key").write_text("!", encoding="ascii")
        with launch("CHAY_THUONG", root, existing_readonly=True) as origin:
            browser = pw.chromium.launch(channel="msedge")
            page = temporary_page(browser, origin, False)
            channels, videos = subscriptions(page, origin)
            page.goto(origin + "/videos")
            expect(page.locator("#manage-channels, #youtube-api-key, #youtube-url")).to_have_count(0)
            expect(page.locator("#discover .clip").first).to_be_visible()
            csrf = page.locator("[name=_csrf]").first.get_attribute("value")
            response = page.request.post(origin + "/videos/sync", form={"_csrf": csrf})
            if response.status != 404:
                raise RuntimeError("Public sync should not be registered")
            print("PASS no public endpoint", flush=True)
            sync(page, origin, "VnExpress")
            expect(page.locator(".story .headline").first).to_be_visible()
            print("PASS VnExpress", page.locator(".story .headline").count(), "visible page items", flush=True)
            current, clips = subscriptions(page, origin)
            if current != channels or not (clips & videos):
                raise RuntimeError("Subscriptions changed")
            page.goto(origin + "/videos")
            expect(page.locator("#discover .clip").first).to_be_visible()
            print("PASS subscriptions before and after", len(current), "channels", len(clips), "clips, JS off")
            browser.close()


if __name__ == "__main__":
    try:
        main()
    except Exception as error:
        raise SystemExit("Incomplete: " + type(error).__name__ + " at line "
                         + str(error.__traceback__.tb_next.tb_lineno)) from None
