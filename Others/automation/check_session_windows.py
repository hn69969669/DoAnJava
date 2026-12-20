"""Offline two-tab acceptance on one disposable demo library and one local origin."""
from check_goal_windows import launch
from playwright.sync_api import expect, sync_playwright
from urllib.parse import urlparse
import tempfile


def examine(origin, reader, plain):
    plain.goto(origin + "/sources")
    for _ in range(2):
        plain.locator('form:has([name=following][value=true]) button').first.click()
    plain.locator('form[action="/sources/sync"] button').first.click()
    for _ in range(40):
        if plain.locator("[data-sync-running=false]").count():
            break
        plain.wait_for_timeout(250)
        plain.reload()
    plain.goto(origin + "/sessions")
    plain.locator("#size").fill("5")
    plain.locator("button[name=preview]").click()
    preview = plain.locator("[data-preview-id]").evaluate_all("nodes => nodes.map(e=>e.dataset.previewId)")
    assert len(preview) == 4
    plain.get_by_role("button", name="Bắt đầu phiên").click()
    expect(plain.locator("progress")).to_have_attribute("max", "4")
    plain.locator(".session-current a[data-read]").click()
    expect(plain.locator(".article-body p").first).to_be_visible()
    plain.locator('main a[href="/sessions"]').first.click()
    expect(plain.locator(".session-current")).to_have_attribute("data-current-id", preview[0])
    reader.goto(origin + "/sessions")
    reader.locator(".session-current a[data-read]").click()
    expect(reader.locator("#viewer[open] .article-body p:not(.notice)").first).to_be_visible()
    reader.keyboard.press("Escape")
    plain.locator('[name=action][value=SAVED]').click()
    reader.locator('[name=action][value=READ]').click()
    for tab in (plain, reader):
        expect(tab.locator("progress")).to_have_attribute("value", "1")
        expect(tab.locator(".session-current")).to_have_attribute("data-current-id", preview[1])
    plain.goto(origin + "/saved")
    expect(plain.locator(".story")).to_have_count(1)
    expect(plain.locator(".story [name=field][value=read] + [name=value]")).to_have_attribute("value","true")
    print("PASS noJS 4/5 preview, both readers, stale second form, saved without marking read", flush=True)
    return preview


def main():
    with tempfile.TemporaryDirectory() as temp, sync_playwright() as pw:
        browser = pw.chromium.launch(channel="msedge")
        reader = browser.new_page(viewport={"width":768, "height":620})
        plain = browser.new_page(java_script_enabled=False, viewport={"width":320, "height":740})
        with launch("CHAY_DEMO", temp) as origin:
            ids = examine(origin, reader, plain)
            reader.goto("about:blank")
            plain.goto("about:blank")
        with launch("CHAY_DEMO", temp, urlparse(origin).port) as restarted:
            assert restarted == origin
            reader.goto(origin + "/lich-su")
            reader.locator(".history-row button").first.click()
            expect(reader.locator("#viewer[open] .article-body p:not(.notice)").first).to_be_visible()
            reader.keyboard.press("Escape")
            plain.goto(origin + "/sessions")
            expect(plain.locator(".session-current")).to_have_attribute("data-current-id", ids[1])
            expect(plain.locator("progress")).to_have_attribute("value", "1")
            plain.locator(".session-end button").click()
            expect(plain.locator("[data-session-status=ENDED]")).to_have_count(1)
            reader.goto(origin + "/")
            cdp = reader.context.new_cdp_session(reader)
            cdp.send("Emulation.setPageScaleFactor", {"pageScaleFactor": 2})
            assert reader.evaluate("visualViewport.scale") == 2
            # CDP pageScaleFactor scales the visual viewport, not the DOM layout.
            # Check the actual hit target after scrolling the heading into view.
            headline = reader.locator(".story .headline").first
            headline.evaluate("a=>window.scrollBy(0,a.getBoundingClientRect().top-80)")
            reader.wait_for_timeout(400)
            point = headline.evaluate("""a=>{
                const rect=a.getBoundingClientRect(), v=visualViewport;
                const x=rect.left+28, y=rect.top+12;
                return [x,y,(x-v.offsetLeft)*v.scale,(y-v.offsetTop)*v.scale,
                        document.elementFromPoint(x,y)?.closest('a')===a];
            }""")
            assert point[4], point
            reader.on("console",lambda msg: print(msg.text) if msg.text.startswith("point ") else None)
            reader.evaluate("""document.addEventListener('mousemove',e=>console.log(
                'point '+e.clientX+','+e.clientY+' '+e.target.className))""")
            reader.mouse.move(*point[:2])
            reader.wait_for_timeout(120)
            scaled = not headline.evaluate("a=>a.matches(':hover')")
            xy = point[2:4] if scaled else point[:2]
            reader.mouse.move(*xy)
            reader.wait_for_timeout(120)
            print("CSS point, visual point, hit test", point, "scaled", scaled, flush=True)
            assert headline.evaluate("a=>a.matches(':hover')")
            reader.mouse.click(*xy)
            expect(reader.locator("#viewer[open] .article-body p:not(.notice)").first).to_be_visible()
            print("PASS same origin history + session 1/4 after restart, early end, reader at 2x visual zoom")
        browser.close()


if __name__ == "__main__":
    main()
