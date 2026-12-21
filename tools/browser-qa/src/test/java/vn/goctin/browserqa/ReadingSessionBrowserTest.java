package vn.goctin.browserqa;

import com.google.gson.JsonObject;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static vn.goctin.browserqa.BrowserHarness.*;
import static vn.goctin.browserqa.DemoLibraryFixture.loadDemo;
import static vn.goctin.browserqa.LocalApp.Mode.DEMO;

@EnabledOnOs(OS.WINDOWS)
class ReadingSessionBrowserTest {
    private static final String DIALOG_BODY = "#viewer[open] .article-body p:not(.notice)";
    @TempDir(cleanup = CleanupMode.ON_SUCCESS) Path temp;
    private final Path root = Path.of(System.getProperty("goctin.root")).toAbsolutePath().normalize();

    @Test
    void twoTabsNoScriptReaderStaleFormAndTwoTimesZoom() throws Exception {
        int port = LocalApp.freePort();
        try (var pw = playwright(); var browser = edge(pw);
             var normal = context(browser, port, true, 768, 620);
             var noScript = context(browser, port, false, 320, 740)) {
            Page reader = normal.newPage();
            Page plain = noScript.newPage();
            List<?> ids;
            try (var demo = LocalApp.start(root, temp, DEMO, port)) {
                String origin = demo.origin;
                loadDemo(plain, origin);
                plain.navigate(origin + "/sessions");
                plain.locator("#size").fill("5");
                var response = plain.waitForResponse(
                    candidate -> candidate.url().equals(origin + "/sessions") && candidate.request().method().equals("POST"),
                    () -> plain.locator("button[name=preview]").click());
                assertEquals(200, response.status(), "Phản hồi xem trước phiên đọc không JavaScript");
                assertThat(plain.locator("[data-preview-id]")).hasCount(4);
                ids = (List<?>) plain.locator("[data-preview-id]").evaluateAll("nodes => nodes.map(e=>e.dataset.previewId)");
                assertEquals(4, ids.size());
                startSession(plain);
                assertThat(plain.locator("progress")).hasAttribute("max", "4");
                plain.locator(".session-current a[data-read]").click();
                assertThat(plain.locator(".article-body p").first()).isVisible();
                plain.locator("main a[href='/sessions']").first().click();
                assertThat(plain.locator(".session-current")).hasAttribute("data-current-id", ids.get(0).toString());
                reader.navigate(origin + "/sessions");
                reader.locator(".session-current a[data-read]").click();
                assertThat(reader.locator(DIALOG_BODY).first()).isVisible();
                reader.keyboard().press("Escape");
                plain.locator("[name=action][value=SAVED]").click();
                reader.locator("[name=action][value=READ]").click();
                for (Page tab : List.of(plain, reader)) {
                    assertThat(tab.locator("progress")).hasAttribute("value", "1");
                    assertThat(tab.locator(".session-current")).hasAttribute("data-current-id", ids.get(1).toString());
                }
                plain.navigate(origin + "/saved");
                assertThat(plain.locator(".story")).hasCount(1);
                assertThat(plain.locator(".story [name=field][value=read] + [name=value]")).hasAttribute("value", "true");
                reader.navigate("about:blank");
                plain.navigate("about:blank");
            }

            try (var demo = LocalApp.start(root, temp, DEMO, port)) {
                reader.navigate(demo.origin + "/lich-su");
                reader.locator(".history-row button").first().click();
                assertThat(reader.locator(DIALOG_BODY).first()).isVisible();
                reader.keyboard().press("Escape");
                plain.navigate(demo.origin + "/sessions");
                assertThat(plain.locator(".session-current")).hasAttribute("data-current-id", ids.get(1).toString());
                assertThat(plain.locator("progress")).hasAttribute("value", "1");
                plain.locator(".session-end button").click();
                assertThat(plain.locator("[data-session-status=ENDED]")).hasCount(1);
                reader.navigate(demo.origin);
                clickAtTwoTimesZoom(reader);
                assertThat(reader.locator(DIALOG_BODY).first()).isVisible();
            }
        }
    }

    private static void startSession(Page page) {
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Bắt đầu phiên")).click();
    }

    private static void clickAtTwoTimesZoom(Page page) {
        var cdp = page.context().newCDPSession(page);
        var scale = new JsonObject();
        scale.addProperty("pageScaleFactor", 2);
        cdp.send("Emulation.setPageScaleFactor", scale);
        assertEquals(2, ((Number) page.evaluate("visualViewport.scale")).intValue());
        var headline = page.locator(".story .headline").first();
        headline.evaluate("a=>window.scrollBy(0,a.getBoundingClientRect().top-80)");
        var point = (List<?>) headline.evaluate("""
            a=>{
              const rect=a.getBoundingClientRect(), v=visualViewport;
              const x=rect.left+28, y=rect.top+12;
              return [x,y,(x-v.offsetLeft)*v.scale,(y-v.offsetTop)*v.scale,
                      document.elementFromPoint(x,y)?.closest('a')===a];
            }
            """);
        assertEquals(true, point.get(4));
        double x = ((Number) point.get(0)).doubleValue();
        double y = ((Number) point.get(1)).doubleValue();
        page.mouse().move(x, y);
        page.waitForTimeout(120);
        boolean hover = (Boolean) headline.evaluate("a=>a.matches(':hover')");
        if (!hover) {
            x = ((Number) point.get(2)).doubleValue();
            y = ((Number) point.get(3)).doubleValue();
            page.mouse().move(x, y);
            page.waitForTimeout(120);
        }
        assertEquals(true, headline.evaluate("a=>a.matches(':hover')"));
        page.mouse().click(x, y);
    }

}
