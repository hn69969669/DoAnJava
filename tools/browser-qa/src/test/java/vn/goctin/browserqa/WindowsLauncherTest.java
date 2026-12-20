package vn.goctin.browserqa;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.io.CleanupMode;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static vn.goctin.browserqa.LocalApp.Mode.*;
import static vn.goctin.browserqa.BrowserHarness.*;
import static vn.goctin.browserqa.DemoLibraryFixture.loadDemo;

@EnabledOnOs(OS.WINDOWS)
class WindowsLauncherTest {
    private static final List<String> SCREENS = List.of("/", "/sessions", "/sources", "/videos", "/backup",
        "/filters", "/saved", "/archive", "/lich-su", "/huong-dan");
    @TempDir(cleanup = CleanupMode.ON_SUCCESS) Path temp;
    private final Path root = Path.of(System.getProperty("goctin.root")).toAbsolutePath().normalize();

    @Test
    void launchModesResponsiveLayoutAndRecovery() throws Exception {
        int port = LocalApp.freePort();
        try (var pw = playwright(); var browser = edge(pw); var context = context(browser, port, true, 1280, 850)) {
            Page page = context.newPage();
            var errors = new ArrayList<String>();
            page.onPageError(errors::add);
            try (var demo = LocalApp.start(root, temp, DEMO, port)) {
                assertLibrary(page, demo.origin, "goctin.v2.demo.mac-dinh.");
                demo.assertBusyPortRefused(port);
                loadDemo(page, demo.origin);
                page.navigate(demo.origin);
                assertThat(page.locator("[data-item-id]")).hasCount(4);
                page.locator("#type-settings").click();
                page.locator("dialog select").last().selectOption("22");
                page.keyboard().press("Escape");
                assertNoOverflow(page, demo.origin);
                page.navigate(demo.origin);
                page.locator("[data-mode=both]").click();
                page.locator(".story h3 a.headline").first().click();
                page.keyboard().press("Escape");
                page.waitForFunction("document.activeElement.matches('.story h3 a.headline')");
                page.navigate(demo.origin + "/sessions");
                page.locator("#include").fill("");
                page.locator("#keywords button").getByText("JavaScript",
                    new Locator.GetByTextOptions().setExact(true)).click();
                assertThat(page.locator("#include")).hasValue("JavaScript");
                page.locator("[data-size='10']").click();
                page.locator("[name=preview]").click();
                assertThat(page.locator("[data-preview-id]")).hasCount(1);
                startSession(page);
                assertThat(page.locator("[data-session-status=OPEN]")).hasCount(1);
                page.navigate("about:blank");
            }

            for (var mode : List.of(NORMAL, PERSONAL)) {
                try (var app = LocalApp.start(root, temp, mode, port)) {
                    assertLibrary(page, app.origin, mode == NORMAL ? "goctin.v2.normal.mac-dinh." : "goctin.v2.personal.youtube-ca-nhan.");
                    assertEquals("16px", page.evaluate("document.documentElement.style.fontSize"));
                    assertThat(page.locator("[data-source-id]")).hasCount(7);
                    page.navigate(app.origin);
                    assertThat(page.locator("#home-setup")).isVisible();
                    page.locator("#home-setup [data-open-appearance]").click();
                    page.locator("#goc-appearance-dark").check();
                    assertThat(page.locator("html")).hasAttribute("data-goc-theme", "dark");
                    page.keyboard().press("Escape");
                    assertEquals(200, page.reload().status(), "Bản tin sau khi đổi giao diện");
                    assertThat(page.locator("html")).hasAttribute("data-goc-theme", "dark");
                    assertThat(page.locator("#home-setup")).isHidden();
                    page.locator("#open-setup").click();
                    page.locator("#home-setup a[href$='youtube-personal']").click();
                    assertThat(page.locator("#youtube-personal")).isVisible();
                    assertThat(page.locator("#youtube-api-key, #manage-channels, #youtube-url")).hasCount(0);
                    assertFalse(Files.exists(temp.resolve("ui-test-key")));
                    page.navigate("about:blank");
                }
            }

            try (var portable = LocalApp.start(root, temp, PORTABLE, port)) {
                assertLibrary(page, portable.origin, "goctin.");
                assertTrue(Files.isRegularFile(temp.resolve("GocTin-Portable/normal/data/goc-tin.mv.db")));
                page.navigate("about:blank");
            }
            try (var demo = LocalApp.start(root, temp, DEMO, port)) {
                assertLibrary(page, demo.origin, "goctin.v2.demo.mac-dinh.");
                assertEquals("22px", page.evaluate("document.documentElement.style.fontSize"));
                page.navigate(demo.origin + "/sessions");
                assertThat(page.locator("[data-session-status=OPEN]")).hasCount(1);
            }
            assertTrue(errors.isEmpty(), () -> "Lỗi JavaScript: " + errors);
        }
    }

    private static void startSession(Page page) {
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Bắt đầu phiên")).click();
    }

    private static void assertLibrary(Page page, String origin, String storage) {
        page.navigate(origin + "/sources");
        assertThat(page.locator("header.site-header")).hasAttribute("data-library-storage", storage);
    }

    private static void assertNoOverflow(Page page, String origin) {
        for (int width : List.of(320, 390, 768, 1280)) {
            page.setViewportSize(width, 850);
            for (String path : SCREENS) {
                page.navigate(origin + path);
                if (path.equals("/")) {
                    for (String layout : List.of("both", "read", "watch")) {
                        page.locator("[data-mode=" + layout + "]").click();
                        assertFits(page, width, path + " " + layout);
                    }
                } else {
                    assertFits(page, width, path);
                }
            }
        }
    }

    private static void assertFits(Page page, int width, String where) {
        assertTrue(((Number) page.evaluate("document.documentElement.scrollWidth")).intValue() <= width,
            () -> "Tràn ngang " + where + " ở " + width + " px");
    }

}
