"""Opt-in browser checks inside YouTubeConnectionFlowTest with its OAuth stub only."""
from playwright.sync_api import sync_playwright, expect
import sys
import os

origin = "http://127.0.0.1:" + str(int(sys.argv[1]))
with sync_playwright() as pw:
    edge = pw.chromium.launch(channel="msedge")
    chrome = pw.chromium.launch(**({"executable_path": os.environ["CHROME_TEST_EXE"]}
                                  if os.environ.get("CHROME_TEST_EXE") else {"channel": "chrome"}))
    try:
        a = edge.new_page(viewport={"width": 390, "height": 850})
        b = chrome.new_page(java_script_enabled=False, viewport={"width": 320, "height": 800})
        errors = []
        for page in (a, b):
            page.on("pageerror", lambda error: errors.append(str(error)))
            page.route("**/*", lambda route: route.continue_() if route.request.url.startswith(origin + "/") else route.abort())
            page.set_default_timeout(7000)
        a.goto(origin + "/videos")
        clip = '[data-clip-id="video000002"]'
        expect(a.locator(clip)).to_have_count(1)
        a.locator(clip + " [value=save]").click()
        expect(a.locator(clip + " [value=remove]")).to_have_count(1)
        a.locator(clip + " [value=hide]").click()
        expect(a.locator(clip)).to_have_count(0)
        b.goto(origin + "/videos?order=hidden")
        expect(b.locator(clip + " [value=remove]")).to_have_count(1)
        b.locator(clip + " [value=show]").click()
        b.goto(origin + "/videos?order=later")
        b.locator(clip + " [value=remove]").click()
        b.reload()
        expect(b.locator(clip)).to_have_count(0)
        a.evaluate("""() => {
          const k = document.querySelector('header').dataset.libraryStorage;
          localStorage.setItem(k+'later', JSON.stringify(['video000002','missing0001']));
        }""")
        a.reload()
        a.locator(".legacy-clips button").click()
        expect(a.locator("main")).to_contain_text("Không đối chiếu được 1 video. Giữ nguyên 1")
        expect(a.locator("input[name=selected]")).to_have_count(0)
        assert a.evaluate("localStorage.getItem(document.querySelector('header').dataset.libraryStorage+'later')").find("video000002") >= 0
        a.goto(origin + "/videos")
        # Reproduce refusal by an embedded player without loading an external site.
        a.evaluate("""() => { window.YT = {
          PlayerState: {PLAYING:1, PAUSED:2, ENDED:0, BUFFERING:3},
          Player: class {
            constructor(frame, options) {
              setTimeout(() => options.events.onError({target:this, data:101}), 30);
            }
            destroy() {}
          }
        }; }""")
        a.locator(clip + " .clip-cover").click()
        expect(a.locator("#viewer")).to_contain_text("Video bị chặn nhúng")
        expect(a.locator("#viewer a.original")).to_have_attribute("href", "https://www.youtube.com/watch?v=video000002")
        a.keyboard.press("Escape")
        expect(a.locator("#viewer iframe")).to_have_count(0)
        assert not errors, errors
        print("PASS Edge JS -> Chrome no JS -> Edge import preview, original retained", edge.version, chrome.version, flush=True)
    finally:
        edge.close()
        chrome.close()
