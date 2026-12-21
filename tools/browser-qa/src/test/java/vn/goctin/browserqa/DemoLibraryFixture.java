package vn.goctin.browserqa;

import com.google.gson.JsonParser;
import com.microsoft.playwright.Page;
import java.util.concurrent.TimeUnit;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

final class DemoLibraryFixture {
    private DemoLibraryFixture() {}

    static void loadDemo(Page page, String origin) {
        page.navigate(origin + "/sources");
        for (int i = 0; i < 2; ++i) {
            page.locator("form[action$='/follow']:has([name=following][value=true]) button").first().click();
        }
        page.locator("form[action='/sources/sync'] button").first().click();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        do {
            var response = page.request().get(origin + "/sources/progress");
            try {
                assertTrue(response.ok(), "Không đọc được tiến độ đồng bộ mẫu");
                var status = JsonParser.parseString(response.text()).getAsJsonObject();
                if (!status.get("running").getAsBoolean() && status.get("message").getAsString().contains("2 nguồn, 0 nguồn lỗi")) {
                    page.navigate(origin + "/");
                    assertThat(page.locator("[data-item-id]")).hasCount(4);
                    return;
                }
            } finally {
                response.dispose();
            }
            page.waitForTimeout(200);
        } while (System.nanoTime() < end);
        fail("Không tải đủ dữ liệu của hai nguồn demo");
    }
}
