package vn.goctin.browserqa;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import java.util.Map;

final class BrowserHarness {
    private BrowserHarness() {}

    static Playwright playwright() {
        return Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
    }

    static Browser edge(Playwright pw) {
        return pw.chromium().launch(new BrowserType.LaunchOptions().setChannel("msedge").setHeadless(true));
    }

    static BrowserContext context(Browser browser, int port, boolean js, int width, int height) {
        var context = browser.newContext(new Browser.NewContextOptions().setJavaScriptEnabled(js).setViewportSize(width, height));
        String prefix = "http://127.0.0.1:" + port + "/";
        context.route("**/*", route -> {
            if (route.request().url().startsWith(prefix)) route.resume();
            else route.abort();
        });
        context.setDefaultTimeout(12_000);
        return context;
    }
}
