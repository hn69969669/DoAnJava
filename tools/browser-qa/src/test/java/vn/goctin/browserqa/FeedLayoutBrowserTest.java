package vn.goctin.browserqa;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledOnOs(OS.WINDOWS)
class FeedLayoutBrowserTest {

    @Test void modeButtonsWorkWithoutScriptAt320pxAndPreserveKeyboardFocusWithScript(@TempDir Path temp)
            throws Exception {
        var root = Path.of(System.getProperty("goctin.root")).toAbsolutePath().normalize();
        int port = LocalApp.freePort();
        try (var app = LocalApp.start(root, temp, LocalApp.Mode.DEMO, port);
                var playwright = BrowserHarness.playwright();
                var browser = BrowserHarness.edge(playwright);
                var nativeContext = BrowserHarness.context(browser, port, false, 320, 700);
                var enhancedContext = BrowserHarness.context(browser, port, true, 320, 700)) {
            var nativePage = nativeContext.newPage();
            nativePage.navigate(app.origin);
            assertThat(nativePage.locator("#feed-layout-form")).isVisible();
            nativePage.locator("[data-mode=watch]").click();
            assertThat(nativePage.locator(".reader-layout")).hasAttribute("data-layout", "watch");
            assertThat(nativePage.locator(".reader-stories")).hasCount(0);
            assertThat(nativePage.locator(".video-stream")).isVisible();
            assertTrue(nativePage.url().endsWith("?layout=watch"));
            nativePage.locator("[data-mode=read]").click();
            assertThat(nativePage.locator(".reader-layout")).hasAttribute("data-layout", "read");
            assertThat(nativePage.locator(".video-stream")).hasCount(0);
            assertTrue(((Number) nativePage.evaluate("document.documentElement.scrollWidth")).intValue() <= 320);

            var page = enhancedContext.newPage();
            page.navigate(app.origin);
            page.evaluate("""
                localStorage.setItem(document.querySelector('.site-header').dataset.libraryStorage + 'mode', 'watch');
                """);
            page.navigate(app.origin);
            assertThat(page.locator(".reader-layout")).hasAttribute("data-layout", "watch");
            page.locator("[data-mode=read]").focus();
            page.keyboard().press("Enter");
            assertThat(page.locator(".reader-layout")).hasAttribute("data-layout", "read");
            page.waitForFunction("document.activeElement.matches('[data-mode=read]')");
            var search = page.locator("form.global-search");
            search.locator("[name=q]").fill("Java");
            search.locator("button").click();
            assertThat(page.locator(".reader-layout")).hasAttribute("data-layout", "both");
            assertTrue(page.url().endsWith("?q=Java"));
        }
    }
}
