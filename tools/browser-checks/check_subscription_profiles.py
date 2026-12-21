"""Live read-only Windows acceptance. No channel names, identifiers or credentials in output."""
import os
import sys
import tempfile
import time
from pathlib import Path
from check_goal_windows import launch
from playwright.sync_api import sync_playwright, expect


def subscriptions(page, origin):
    deadline = time.monotonic() + 120
    while time.monotonic() < deadline:
        result = page.request.get(origin + "/videos/discover").json()
        if not result["loading"]:
            channels = {channel["id"] for channel in result["channelOptions"]}
            videos = {clip["id"] for clip in result["clips"]}
            if not channels or not videos or result["pending"]:
                raise RuntimeError("Incomplete subscriptions")
            return channels, videos
        time.sleep(1)
    raise TimeoutError()


def temporary_page(browser, origin, js):
    page = browser.new_page(java_script_enabled=js, viewport={"width":390, "height":850})
    page.route("**/*", lambda r: r.continue_() if r.request.url.startswith(origin + "/") else r.abort())
    page.set_default_timeout(15000)
    return page


def check():
    if sys.argv[1:] != ["--existing-readonly"]:
        raise SystemExit("Requires explicit --existing-readonly and approved account access")
    if not (Path(os.environ["LOCALAPPDATA"]) / "GocTin/oauth/youtube-goctin.dpapi").is_file():
        raise SystemExit("No Windows connection")
    with tempfile.TemporaryDirectory() as root, sync_playwright() as pw:
        edge = pw.chromium.launch(channel="msedge")
        chrome = pw.chromium.launch(executable_path=os.environ["CHROME_TEST_EXE"])
        print(edge.version, chrome.version, flush=True)
        with launch("CHAY_THUONG", root, existing_readonly=True) as origin:
            page = temporary_page(edge, origin, True)
            channels, videos = subscriptions(page, origin)
            page.goto(origin + "/videos")
            clip = page.locator(".clip").first
            video = clip.get_attribute("data-clip-id")
            assert video in videos
            selector = '[data-clip-id="' + video + '"]'
            row = page.locator(selector)
            row.locator("[value=save]").click()
            expect(row.locator("[value=remove]")).to_be_visible()
            # Reload in a second browser before the next write to check the server state.
            plain = temporary_page(chrome, origin, False)
            plain.goto(origin + "/videos?order=later")
            expect(plain.locator(selector)).to_have_count(1)
            plain.locator(selector + " [value=hide]").click()
            page.goto(origin + "/videos?order=hidden")
            expect(page.locator(selector + " [value=remove]")).to_have_count(1)
            print("PASS normal, channels",len(channels),"clips",len(videos),"Edge save -> Chrome no JS hide -> Edge both flags",flush=True)
            page.close()
            plain.close()
        with launch("MO_GOC_TIN_CA_NHAN", root, existing_readonly=True) as origin:
            other = temporary_page(chrome, origin, False)
            current, clips = subscriptions(other, origin)
            assert current == channels and video in clips
            other.goto(origin + "/videos?limit=500")
            expect(other.locator(selector + " [value=save]")).to_have_count(1)
            for order in ("hidden", "later"):
                other.goto(origin + "/videos?order=" + order)
                expect(other.locator(".clip")).to_have_count(0)
            print("PASS personal, same subscriptions and same video, neither flag inherited",flush=True)
            other.close()
        assert len(list(Path(root).rglob("goctin.mv.db"))) == 2
        print("PASS two distinct temporary H2 files",flush=True)
        chrome.close()
        edge.close()


if __name__ == "__main__":
    try:
        check()
    except Exception as error:
        raise SystemExit("Check incomplete: " + type(error).__name__ + " at line "
                         + str(error.__traceback__.tb_next.tb_lineno)) from None
