package vn.goctin.reader;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import java.util.stream.IntStream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import vn.goctin.content.ContentItem;
import vn.goctin.content.ContentRepository;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:saved-pagination;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class SavedPaginationTest {
    @Value("${local.server.port}") int port;
    @Autowired ContentRepository content;
    @Autowired ItemStates states;
    private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test void returnsToTheLastAvailableSavedPageAfterUnsavingItsOnlyItem() throws Exception {
        var empty = page(uri("/saved?page=9999"));
        assertThat(empty.select(".empty h2").text()).isEqualTo("Chưa lưu bài nào");
        assertThat(empty.select(".pager")).isEmpty();

        var now = Instant.parse("2026-01-01T00:00:00Z");
        var items = content.saveAll(IntStream.rangeClosed(1, 21).mapToObj(index -> {
            var time = now.plusSeconds(index);
            var item = new ContentItem(String.format(Locale.ROOT, "%064x", index),
                "Nguồn thử", "https://example.org/bai/" + index, time);
            item.enrich("Bài " + index, null, null, time, time);
            return item;
        }).toList());
        for (var item : items) states.set(item.getId(), "saved", true);
        long oldest = items.getFirst().getId();

        var second = page(uri("/saved?page=1"));
        assertThat(second.select("article[data-item-id]").eachAttr("data-item-id"))
            .containsExactly(Long.toString(oldest));
        assertThat(page(uri("/saved?page=9999")).select("article[data-item-id]").eachAttr("data-item-id"))
            .containsExactly(Long.toString(oldest));
        var form = second.selectFirst("article form:has(input[name=field][value=saved])");
        assertThat(form.selectFirst("input[name=page]").val()).isEqualTo("1");
        var csrf = URLEncoder.encode(form.selectFirst("input[name=_csrf]").val(), StandardCharsets.UTF_8);
        var request = HttpRequest.newBuilder(uri(form.attr("action")))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("view=saved&page=1&field=saved&value=false&_csrf=" + csrf)).build();
        var result = browser.send(request, HttpResponse.BodyHandlers.discarding());
        assertThat(result.statusCode()).isEqualTo(302);
        var after = page(uri("/saved").resolve(result.headers().firstValue("Location").orElseThrow()));
        assertThat(after.select("article[data-item-id]").eachAttr("data-item-id"))
            .hasSize(20).doesNotContain(Long.toString(oldest));
        assertThat(after.select("article input[name=page]").eachAttr("value")).containsOnly("0");
        assertThat(after.select(".pager")).isEmpty();
        assertThat(content.existsById(oldest)).isTrue();
    }

    private Document page(URI uri) throws Exception {
        var result = browser.send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(result.statusCode()).isEqualTo(200);
        return Jsoup.parse(result.body());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
}
