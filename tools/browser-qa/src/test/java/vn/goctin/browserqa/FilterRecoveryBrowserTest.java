package vn.goctin.browserqa;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class FilterRecoveryBrowserTest {
    private final Path root = Path.of(System.getProperty("goctin.root")).toAbsolutePath().normalize();

    @Test
    void sourceSpecificFiltersAndExpiredFormWorkWithoutJavascript(@TempDir Path temp) throws Exception {
        int port = LocalApp.freePort();
        try (var app = LocalApp.start(root, temp, LocalApp.Mode.DEMO, port);
             var playwright = BrowserHarness.playwright(); var browser = BrowserHarness.edge(playwright);
             var context = BrowserHarness.context(browser, port, false, 390, 820)) {
            var page = context.newPage();
            page.navigate(app.origin + "/sources");
            for (int i = 0; i < 2; i++) {
                page.locator("form:has([name=following][value=true]) button").first().click();
            }
            page.locator("form[action='/sources/sync'] button").first().click();
            awaitFourStories(page, app.origin);

            page.navigate(app.origin + "/filters");
            save(page, "JavaScript", "pubg", "YOUTUBE");
            page.reload();
            assertThat(page.locator("[name=scope][value=YOUTUBE]")).isChecked();
            assertThat(page.locator(".stored-keyword")).hasCount(2);
            page.navigate(app.origin + "/");
            assertThat(page.locator(".story")).hasCount(4);
            page.navigate(app.origin + "/filters");
            save(page, "JavaScript", "", "RSS");
            page.navigate(app.origin + "/");
            assertThat(page.locator(".story")).hasCount(1);
            page.navigate(app.origin + "/filters");
            save(page, "Java", "", "BOTH");
            page.navigate(app.origin + "/");
            var headlines = page.locator(".story .headline").allInnerTexts();
            assertFalse(headlines.isEmpty());
            assertTrue(headlines.stream().noneMatch(title -> title.contains("JavaScript")));
            page.navigate(app.origin + "/filters");
            page.locator(".stored-keyword").first().click();
            page.navigate(app.origin + "/");
            assertThat(page.locator(".story")).hasCount(4);

            page.navigate(app.origin + "/filters");
            context.clearCookies();
            var denied = page.waitForResponse(response -> response.url().equals(app.origin + "/filters")
                && response.request().method().equals("POST"), () -> save(page, "nevercommitted", "", "RSS"));
            assertEquals(403, denied.status());
            assertThat(page).hasTitle("Yêu cầu bị từ chối · Góc Tin");
            assertThat(page.locator("main")).containsText("thử lại");
            assertThat(page.locator("body")).not().containsText("nevercommitted");
            assertThat(page.locator("form[method=post]")).hasCount(0);
            page.locator("main a[href='/filters']").click();
            assertThat(page.locator("#include")).hasValue("");
        }
    }

    private static void awaitFourStories(Page page, String origin) {
        for (int i = 0; i < 60; i++) {
            page.navigate(origin + "/");
            if (page.locator(".story").count() == 4) return;
            page.waitForTimeout(250);
        }
        assertThat(page.locator(".story")).hasCount(4);
    }

    private static void save(Page page, String include, String exclude, String scope) {
        page.locator("#include").fill(include);
        page.locator("#exclude").fill(exclude);
        page.locator("[name=scope][value=" + scope + "]").check();
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Lưu và xem thử").setExact(true)).click();
    }
}
