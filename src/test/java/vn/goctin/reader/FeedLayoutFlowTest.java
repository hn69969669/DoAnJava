package vn.goctin.reader;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import vn.goctin.video.VideoService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:goctin-feed-layout;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"demo", "test"})
class FeedLayoutFlowTest {
    @Value("${local.server.port}") int port;
    @MockitoSpyBean VideoService videos;
    @MockitoSpyBean ReaderFeed articles;
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test void nativeModeSelectionRendersAndLoadsOnlyTheRequestedStreams() throws Exception {
        var first = get("/");
        assertLayout(first, "both", true, true);
        assertThat(first.select("#interest-setup form[method=get]")).hasSize(1);
        var mode = first.selectFirst("#feed-layout-form");
        assertThat(mode.attr("method")).isEqualTo("get");
        assertThat(mode.select("[name=layout]").eachAttr("value")).containsExactly("both", "read", "watch");

        post(first.selectFirst("form[action=/sources/start]").attr("action"),
            csrf(first, "form[action=/sources/start]") + "&background=false");
        clearInvocations(videos);
        var reading = get("/?layout=read");
        assertLayout(reading, "read", true, false);
        assertThat(reading.select(".story .headline")).isNotEmpty();
        verify(videos, never()).recentVideos(anyList());
        assertThat(reading.select("form.source-choice [name=layout]").eachAttr("value")).containsExactly("read");

        var card = reading.selectFirst(".story .headline");
        var articlePage = get(card.attr("href"));
        assertThat(articlePage.selectFirst("a.text-link").attr("href")).contains("layout=read");
        var saved = reading.selectFirst(".story form:has(input[name=field][value=saved])");
        var savedUrl = post(saved.attr("action"), csrf(reading, ".story form:has(input[name=field][value=saved])")
            + "&field=saved&value=true&view=feed&layout=read");
        assertThat(savedUrl).startsWith("/?").contains("layout=read");
        var refresh = reading.selectFirst("form[action=/sources/refresh-home]");
        assertThat(refresh.select("[name=layout]").eachAttr("value")).containsExactly("read");
        var refreshUrl = post(refresh.attr("action"), csrf(reading, "form[action=/sources/refresh-home]") + "&layout=read");
        assertThat(refreshUrl).startsWith("/?").contains("layout=read");

        clearInvocations(articles);
        var videoOnly = get("/?layout=watch&q=QA&page=2&source=1");
        assertLayout(videoOnly, "watch", false, true);
        assertThat(videoOnly.select("#feed-layout-form input[name=q]").eachAttr("value")).containsExactly("QA");
        assertThat(videoOnly.select("#feed-layout-form input[name=page]").eachAttr("value")).containsExactly("2");
        assertThat(videoOnly.select("#feed-layout-form input[name=source]").eachAttr("value")).containsExactly("1");
        assertThat(videoOnly.select("form.global-search input[name=layout]")).isEmpty();
        verify(articles, never()).page(anyInt(), nullable(Long.class), anyBoolean(), anyString(), anyList());

        assertLayout(get("/?q=Java"), "both", true, true);
        var untrusted = get("/?layout=https%3A%2F%2Fexample.test%2Fmalicious-layout");
        assertLayout(untrusted, "both", true, true);
        assertThat(untrusted.html()).doesNotContain("https://example.test/malicious-layout");
        assertThat(get("/saved?layout=watch").select(".reader-stories")).hasSize(1);
    }

    private static void assertLayout(Document page, String mode, boolean articles, boolean videos) {
        assertThat(page.selectFirst(".reader-layout").attr("data-layout")).isEqualTo(mode);
        assertThat(page.select("#feed-layout-form [aria-pressed=true]").eachAttr("value")).containsExactly(mode);
        assertThat(page.select(".reader-stories")).hasSize(articles ? 1 : 0);
        assertThat(page.select(".video-stream")).hasSize(videos ? 1 : 0);
    }

    private static String csrf(Document document, String form) {
        var value = document.selectFirst(form).selectFirst("input[name=_csrf]").val();
        return "_csrf=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private Document get(String path) throws Exception {
        var response = client.send(HttpRequest.newBuilder(uri(path)).GET().build(),
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.statusCode()).as(path).isEqualTo(200);
        return Jsoup.parse(response.body());
    }

    private String post(String path, String body) throws Exception {
        var response = client.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.discarding());
        assertThat(response.statusCode()).as(path).isEqualTo(302);
        var location = URI.create(response.headers().firstValue("Location").orElseThrow());
        return location.getRawPath() + (location.getRawQuery() == null ? "" : "?" + location.getRawQuery());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
}
