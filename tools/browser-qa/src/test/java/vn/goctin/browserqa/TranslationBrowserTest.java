package vn.goctin.browserqa;

import com.microsoft.playwright.options.AriaRole;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class TranslationBrowserTest {
    private static final String TITLE = "A satellite reads the weather";
    private static final String EXCERPT = "An offline fixture with two short sentences.";
    private static final String VI_TITLE = "Tiêu đề mô phỏng";
    private static final String VI_EXCERPT = "Tóm tắt mô phỏng";

    @Test void englishArticleTranslatesInBrowserAndPassesVietnameseTextToSpeech(@TempDir Path scratch)
            throws Exception {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"), "Windows launcher + existing Edge required");
        var root = Path.of(System.getProperty("goctin.root")).toAbsolutePath().normalize();
        var migrations = Files.createDirectory(scratch.resolve("translation-fixture"));
        Files.writeString(migrations.resolve("V999999__browser_translation_fixture.sql"), """
            INSERT INTO source_target (id, catalog_key, publisher, connector, label, locator, status)
                VALUES (8101, 'nasa-news', 'NASA', 'RSS', 'NASA fixture',
                        'https://www.nasa.gov/news-release/feed/', 'OK');
            INSERT INTO content_item (id, platform, item_type, identity_key, publisher, title, excerpt,
                    original_url, published_at, first_seen, updated_at, available, language)
                VALUES (8102, 'NEWS', 'ARTICLE', 'browser-translation-fixture', 'NASA', '%s', '%s',
                    'https://example.test/translation-fixture', CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, TRUE, 'en');
            INSERT INTO item_source (item_id, source_id, feed_id) VALUES (8102, 8101, 'qa-article');
            INSERT INTO subscription (profile_id, source_id) VALUES (1, 8101);
            """.formatted(TITLE, EXCERPT));

        // Optional parity with the previous operator check: explicit local fixture port only.
        var localPort = System.getProperty("goctin.translation.port");
        try (var fixture = localPort == null ? new TranslatorFixture() : null) {
            int translatorPort = fixture == null ? Integer.parseInt(localPort) : fixture.port();
            int appPort = LocalApp.freePort();
            try (var app = LocalApp.startWithLocalTranslation(root, scratch, appPort, translatorPort, migrations);
                    var playwright = BrowserHarness.playwright();
                    var browser = BrowserHarness.edge(playwright);
                    var context = BrowserHarness.context(browser, appPort, true, 900, 700)) {
                var page = context.newPage();
                page.addInitScript("""
                    window.qaSpoken = [];
                    Object.defineProperty(window, 'SpeechSynthesisUtterance', {value: class {
                      constructor(text) { this.text = text; }
                    }});
                    Object.defineProperty(window, 'speechSynthesis', {value: {
                      getVoices() { return [{name: 'QA Vietnamese', lang: 'vi-VN', localService: true}]; },
                      speak(utterance) { window.qaSpoken.push({lang: utterance.lang, text: utterance.text}); },
                      cancel() {}, addEventListener() {}, removeEventListener() {}
                    }});
                    """);
                page.navigate(app.origin);
                page.locator(".story .headline").filter(new com.microsoft.playwright.Locator.FilterOptions()
                    .setHasText(TITLE)).click();
                var viewer = page.locator("#viewer");
                assertThat(viewer).containsText(TITLE);
                assertThat(viewer).containsText(EXCERPT);
                if (fixture != null) assertEquals(0, fixture.requests.get());

                var bilingual = viewer.getByRole(AriaRole.BUTTON,
                    new com.microsoft.playwright.Locator.GetByRoleOptions().setName("Song ngữ").setExact(true));
                var translated = page.waitForResponse(response -> response.url().contains("/api/articles/8102/translation"),
                    bilingual::click);
                assertEquals(200, translated.status());
                assertThat(viewer).containsText(TITLE);
                if (fixture != null) {
                    assertEquals(1, fixture.requests.get());
                    assertTrue(fixture.body.get().contains("\"q\":[\"" + TITLE + "\",\"" + EXCERPT + "\"]"));
                    assertThat(viewer).containsText(VI_TITLE);
                    assertThat(viewer).containsText(VI_EXCERPT);
                }
                assertEquals(0, ((Number) page.evaluate("window.qaSpoken.length")).intValue());
                var speak = viewer.getByRole(AriaRole.BUTTON,
                    new com.microsoft.playwright.Locator.GetByRoleOptions().setName("Nghe tiếng Việt").setExact(true));
                speak.click();
                assertEquals("vi-VN", page.evaluate("window.qaSpoken[0].lang"));
                var spoken = (String) page.evaluate("window.qaSpoken[0].text");
                assertTrue(!spoken.isBlank());
                if (fixture != null) assertTrue(spoken.contains(VI_TITLE));
            }
        }
    }

    private static final class TranslatorFixture implements AutoCloseable {
        private final HttpServer server;
        final AtomicInteger requests = new AtomicInteger();
        final AtomicReference<String> body = new AtomicReference<>();

        TranslatorFixture() throws IOException {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            server.createContext("/translate", exchange -> {
                try (exchange) {
                    var requestBody = new String(exchange.getRequestBody().readNBytes(4096), StandardCharsets.UTF_8);
                    requests.incrementAndGet();
                    body.set(requestBody);
                    if (!"POST".equals(exchange.getRequestMethod())
                            || !"/translate".equals(exchange.getRequestURI().getPath())
                            || !requestBody.contains("\"source\":\"en\"")
                            || !requestBody.contains("\"target\":\"vi\"")
                            || !requestBody.contains("\"format\":\"text\"")
                            || requestBody.contains("\"api_key\"")
                            || exchange.getRequestHeaders().containsKey("X-Goog-Api-Key")) {
                        exchange.sendResponseHeaders(400, -1);
                        return;
                    }
                    byte[] bytes = ("{\"translatedText\":[\"" + VI_TITLE + "\",\"" + VI_EXCERPT + "\"]}")
                        .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                }
            });
            server.start();
        }

        int port() { return server.getAddress().getPort(); }
        @Override public void close() { server.stop(0); }
    }
}
