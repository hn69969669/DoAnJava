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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:goctin-topic-suggestions;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"demo", "test"})
class TopicSuggestionsFlowTest {
    @Value("${local.server.port}") int port;
    @Autowired ReaderRules rules;
    private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test void serverRendersTopicsWithoutJavascriptAndPreviewChangesOnlyAfterSave() throws Exception {
        var home = get("/");
        assertThat(home.select("#interest-setup form[method=get] input[name=topics]").eachAttr("value"))
            .containsExactlyElementsOf(TopicSuggestions.topics().stream().map(TopicSuggestions.Topic::id).toList());
        assertThat(home.selectFirst("#interest-setup").hasAttr("hidden")).isFalse();
        assertThat(get("/sessions").select("#topic option").eachAttr("value"))
            .containsExactlyElementsOf(TopicSuggestions.topics().stream().map(TopicSuggestions.Topic::id).toList());

        rules.replace("JAVA", "pubg", ReaderRules.Scope.BOTH);
        var draft = get("/filters?topics=programming&topics=gaming&view=excluded");
        assertThat(draft.selectFirst("#include").val().lines().toList()).contains("JAVA", "game")
            .doesNotContain("Java", "PUBG");
        assertThat(draft.selectFirst("#exclude").val()).isEqualTo("pubg");
        assertThat(draft.selectFirst("#filter-draft-status").text()).contains("Chưa áp dụng");
        assertThat(draft.selectFirst("#filter-scope input[checked]").val()).isEqualTo("BOTH");
        assertThat(draft.select("#active-filters .stored-keyword").eachAttr("value")).containsExactly("JAVA", "pubg");
        assertThat(draft.selectFirst("a[href*=view=excluded][aria-current=page]").attr("href")).contains("view=excluded");
        assertThat(get("/filters").selectFirst("#include").val()).isEqualTo("JAVA");

        var exclusions = get("/filters?topics=shopping&destination=exclude");
        assertThat(exclusions.selectFirst("#exclude").val().lines().toList()).contains("pubg", "khuyến mãi");
        assertThat(get("/filters?topics=%3Cscript%3E").selectFirst("#include").val()).isEqualTo("JAVA");

        var form = draft.selectFirst("form.filter-form");
        var token = form.selectFirst("input[name=_csrf]").val();
        var result = browser.send(HttpRequest.newBuilder(uri("/filters"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("_csrf=" + enc(token) + "&scope=BOTH&include="
                + enc(draft.selectFirst("#include").val()) + "&exclude=pubg"))
            .build(), HttpResponse.BodyHandlers.discarding());
        assertThat(result.statusCode()).isEqualTo(302);
        assertThat(get("/filters").select("#active-filters .stored-keyword").eachAttr("value")).contains("game");
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }

    private Document get(String url) throws Exception {
        var response = browser.send(HttpRequest.newBuilder(uri(url)).GET().build(),
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(response.statusCode()).as(url).isEqualTo(200);
        return Jsoup.parse(response.body());
    }

    private static String enc(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
}
