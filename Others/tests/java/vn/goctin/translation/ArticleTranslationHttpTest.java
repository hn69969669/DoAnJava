package vn.goctin.translation;

import com.sun.net.httpserver.HttpServer;
import vn.goctin.content.ContentItem;
import vn.goctin.content.ContentRepository;
import java.io.IOException;
import java.net.CookieManager;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:article-translation-http;DB_CLOSE_DELAY=-1",
    "app.translation.enabled=true", "app.translation.provider=libretranslate",
    "app.sync.scheduled-enabled=false", "app.youtube.public-sync-enabled=false"
})
@ActiveProfiles("test")
class ArticleTranslationHttpTest {
    private static final AtomicInteger REQUESTS = new AtomicInteger();
    private static HttpServer provider;

    @Value("${local.server.port}") int port;
    @Autowired ContentRepository content;

    private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) throws IOException {
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/translate", exchange -> {
            REQUESTS.incrementAndGet();
            var payload = JsonMapper.builder().build().readTree(exchange.getRequestBody().readAllBytes());
            if (!"A translation trial".equals(payload.path("q").get(0).asString())
                    || !"Lorem ipsum".equals(payload.path("q").get(1).asString())) {
                exchange.sendResponseHeaders(400, -1);
            } else {
                byte[] json = "{\"translatedText\":[\"Bài thử dịch\",\"Tóm tắt của bài\"]}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                exchange.sendResponseHeaders(200, json.length);
                exchange.getResponseBody().write(json);
            }
            exchange.close();
        });
        provider.start();
        registry.add("app.translation.url", () -> "http://127.0.0.1:" + provider.getAddress().getPort() + "/translate");
    }

    @AfterAll static void stopProvider() { if (provider != null) provider.stop(0); }

    @Test void englishTranslationRequiresCsrfAndNeverTranslatesVietnamese() throws Exception {
        long en = addArticle("en", "A translation trial", "Lorem ipsum");
        long vi = addArticle("vi", "Bài tiếng Việt", "Không cần dịch");
        var originalPage = browser.send(HttpRequest.newBuilder(uri("/sources")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(originalPage.statusCode()).isEqualTo(200);
        String csrf = Objects.requireNonNull(Jsoup.parse(originalPage.body()).selectFirst("input[name=_csrf]")).val();
        assertThat(csrf).isNotBlank();
        assertThat(post(en, null).statusCode()).isEqualTo(403);
        assertThat(post(vi, csrf).statusCode()).isEqualTo(404);
        assertThat(REQUESTS).hasValue(0);

        var translated = post(en, csrf);
        assertThat(translated.statusCode()).isEqualTo(200);
        var json = JsonMapper.builder().build().readTree(translated.body());
        assertThat(json.path("title").asString()).isEqualTo("Bài thử dịch");
        assertThat(json.path("summary").asString()).isEqualTo("Tóm tắt của bài");
        assertThat(translated.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(post(en, csrf).statusCode()).isEqualTo(200);
        assertThat(REQUESTS).hasValue(1);
        assertThat(content.findById(en).orElseThrow().getTitle()).isEqualTo("A translation trial");
    }

    private long addArticle(String lang, String title, String excerpt) {
        var now = Instant.now();
        var item = new ContentItem("translation-" + lang, "English source fixture",
            "https://example.org/translation-" + lang, now, lang);
        item.enrich(title, excerpt, null, now, now);
        return content.save(item).getId();
    }

    private HttpResponse<String> post(long id, String csrf) throws Exception {
        var req = HttpRequest.newBuilder(uri("/api/articles/" + id + "/translation"))
            .POST(HttpRequest.BodyPublishers.noBody()).header("Accept", "application/json");
        if (csrf != null) req.header("X-CSRF-TOKEN", csrf);
        return browser.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
}
