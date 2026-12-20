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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import vn.goctin.source.ArticlePage;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:reader-languages;DB_CLOSE_DELAY=-1",
    "app.sync.scheduled-enabled=false", "app.youtube.public-sync-enabled=false"
})
@ActiveProfiles("test")
class ArticleLanguageReaderTest {
    @Value("${local.server.port}") int port;
    @Autowired ContentRepository content;
    @MockitoSpyBean ArticlePage pages;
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

        var fragment = get("/items/" + id + "/reader-fragment");
        assertThat(fragment.statusCode()).isEqualTo(200);
        assertThat(fragment.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("text/html"));
        var reader = Jsoup.parse(fragment.body()).selectFirst("[data-reader-id]");
        assertThat(reader).isNotNull();
        assertThat(reader.attr("data-reader-id")).isEqualTo(Long.toString(id));
        assertThat(reader.attr("data-article-language")).isEqualTo("en");
        assertThat(reader.select("[data-reader-title]").eachText()).containsExactly("Read the original");
        assertThat(reader.select("[data-reader-excerpt]").eachText()).containsExactly("News feed excerpt");
        assertThat(reader.select("[data-reader-original]").eachAttr("href")).containsExactly(article.getOriginalUrl());
        assertThat(reader.select(".article-body").first().children()).isEmpty();
        assertThat(get("/items/9223372036854775807/reader-fragment").statusCode()).isEqualTo(404);
        verify(pages, never()).load(anyString());
    }

    @Test void vietnameseFragmentCarriesOneCurrentEscapedSnapshotAndReadsThePublisherOnce() throws Exception {
        var now = Instant.now();
        var url = "https://vnexpress.net/article-fragment-fixture.html";
        var article = new ContentItem("vietnamese-fragment-fixture", "Báo mẫu", url, now, "vi");
        article.enrich("Tiêu đề <mẫu>", "Tóm tắt mới", null, now, now);
        long id = content.save(article).getId();
        doReturn(List.of(new ArticlePage.Block("lead", "Tóm tắt mới", null, null),
            new ArticlePage.Block("p", "Nội dung <mẫu> và chữ.", null, null))).when(pages).load(url);

        var response = get("/items/" + id + "/reader-fragment");
        assertThat(response.statusCode()).isEqualTo(200);
        var reader = Jsoup.parse(response.body()).selectFirst("[data-reader-id]");
        assertThat(reader).isNotNull();
        assertThat(reader.attr("data-article-language")).isEqualTo("vi");
        assertThat(reader.selectFirst("[data-reader-title]").text()).isEqualTo("Tiêu đề <mẫu>");
        assertThat(reader.selectFirst("[data-reader-publisher]").text()).isEqualTo("Báo mẫu");
        assertThat(reader.selectFirst("[data-reader-excerpt]").text()).isEqualTo("Tóm tắt mới");
        assertThat(reader.selectFirst(".article-body").attr("data-excerpt")).isEqualTo("false");
        assertThat(reader.select(".article-body p").eachText()).containsExactly("Tóm tắt mới", "Nội dung <mẫu> và chữ.");
        assertThat(reader.select("mẫu, form")).isEmpty();
        verify(pages, times(1)).load(url);
    }

    private HttpResponse<String> get(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build();
        return browser.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
