package vn.goctin.reader;

import vn.goctin.content.ContentItem;
import vn.goctin.content.ContentRepository;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:reader-languages;DB_CLOSE_DELAY=-1",
    "app.sync.scheduled-enabled=false", "app.youtube.public-sync-enabled=false"
})
@ActiveProfiles("test")
class ArticleLanguageReaderTest {
    @Value("${local.server.port}") int port;
    @Autowired ContentRepository content;
    private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test void historyCanOpenEnglishRssTextWithoutScrapingThePublisher() throws Exception {
        var now = Instant.now();
        var article = new ContentItem("article-language-reader", "English publisher",
            "https://example.org/english-rss-item", now, "en");
        article.enrich("Read the original", "News feed excerpt", null, now, now);
        long id = content.save(article).getId();

        var page = get("/lich-su");
        assertThat(page.statusCode()).isEqualTo(200);
        var document = Jsoup.parse(page.body());
        var viewer = document.selectFirst("#viewer");
        assertThat(viewer).isNotNull();
        assertThat(viewer.attr("data-csrf-header")).isEqualTo("X-CSRF-TOKEN");
        assertThat(viewer.attr("data-csrf-token")).isNotBlank();
        assertThat(viewer.attr("data-article-base")).isEqualTo("/items");
        assertThat(viewer.attr("data-translation-base")).isEqualTo("/api/articles");
        assertThat(document.select("script[src=/article-languages.js]")).hasSize(1);

        var source = get("/items/" + id + "/read?view=archive&q=feed&page=2");
        assertThat(source.statusCode()).isEqualTo(200);
        var html = Jsoup.parse(source.body());
        assertThat(html.select("main").text()).contains("Read the original", "News feed excerpt", "RSS");
        assertThat(html.select("a.original").attr("href")).isEqualTo(article.getOriginalUrl());
        assertThat(html.select("main form input[name=_csrf]")).hasSize(2);
        assertThat(html.select("main form input[name=page]").eachAttr("value")).containsOnly("2");
        assertThat(html.select("main a.text-link").attr("href")).startsWith("/archive?").contains("q=feed", "page=2");
        assertThat(get("/items/9223372036854775807/read").statusCode()).isEqualTo(404);
        assertThat(get("/items/" + id + "/read?page=-1").statusCode()).isEqualTo(400);

        var metadata = get("/items/" + id + "/reader-text");
        assertThat(metadata.statusCode()).isEqualTo(200);
        var actual = JsonMapper.builder().build().readTree(metadata.body());
        assertThat(actual.path("language").asString()).isEqualTo("en");
        assertThat(actual.path("title").asString()).isEqualTo("Read the original");
        assertThat(actual.path("excerpt").asString()).isEqualTo("News feed excerpt");
        assertThat(actual.path("originalUrl").asString()).isEqualTo("https://example.org/english-rss-item");
        assertThat(get("/items/" + id + "/body").body()).isEqualTo("[]");
        assertThat(get("/items/9223372036854775807/reader-text").statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> get(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build();
        return browser.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
