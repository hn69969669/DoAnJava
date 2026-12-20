"""Shared session setup for the opt-in long idle/expiry check."""
from playwright.sync_api import expect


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
