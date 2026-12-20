package vn.goctin.video.youtube;

import vn.goctin.source.FeedCatalog;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:youtube-api-key-flow;DB_CLOSE_DELAY=-1",
    "server.address=127.0.0.1", "app.sync.scheduled-enabled=false", "GOCTIN_YOUTUBE_SYNC_ENABLED=false"
})
@ActiveProfiles({"test", "m4"})
@Import(YouTubeApiKeyFlowTest.FixtureConfig.class)
class YouTubeApiKeyFlowTest {
    // Deliberately not a Google-formatted key; the provider connection is a local stub.
    private static final String KEY = "test_local_youtube_key_12345";
    private static final String INVALID = "invalid!key";
    private static final String CHANNEL = "UCabcdefghijklmnopqrstuv";
    private static final String VIDEO = "stubvideo01";
    private static final String SAVE = "/videos/api-key";
    private static final String REMOVE = SAVE + "/remove";

    @TempDir static Path temp;
    @Value("${local.server.port}") int port;
    @Autowired FeedCatalog catalog;
    @Autowired JdbcClient jdbc;
    @Autowired ProviderStub stub;

    private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @DynamicPropertySource
    static void fixtureProperties(DynamicPropertyRegistry properties) {
        properties.add("app.youtube.api-key-file", () -> temp.resolve("youtube-api-key").toString());
    }

    @Test
    void showsOfficialKeyInstructionsBeforeTheKeyForm() throws Exception {
        var view = Jsoup.parse(get("/videos"));
        var guide = view.selectFirst("#youtube-credentials > details#youtube-key-setup");
        assertThat(guide).isNotNull();
        assertThat(guide.select("ol > li")).hasSize(4);
        assertThat(guide.select("a[href]").eachAttr("href")).contains(
            "https://console.cloud.google.com/projectcreate",
            "https://console.cloud.google.com/apis/library/youtube.googleapis.com",
            "https://console.cloud.google.com/apis/credentials",
            "https://docs.cloud.google.com/docs/authentication/api-keys");
        assertThat(view.select("#youtube-key-setup + form[action='/videos/api-key']")).hasSize(1);
        assertThat(guide.text()).contains("OAuth", "YouTube Data API v3");
    }

    @Test
    void nonDemoStartupUsesTheConfiguredVietnameseAndEnglishPublisherFeeds() throws Exception {
        assertThat(catalog.rss()).extracting(FeedCatalog.Entry::key)
            .containsExactly("vnexpress-technology", "thanhnien-technology", "dantri-technology", "nhandan-technology",
                    "nasa-news", "nist-news", "noaa-news");
        assertThat(catalog.rss()).extracting(FeedCatalog.Entry::fixture).containsOnlyNulls();
        assertThat(catalog.rss()).extracting(feed -> feed.url().toString()).containsExactly(
            "https://vnexpress.net/rss/khoa-hoc-cong-nghe.rss",
            "https://thanhnien.vn/rss/cong-nghe.rss",
            "https://dantri.com.vn/rss/cong-nghe.rss",
            "https://nhandan.vn/rss/khoahoc-congnghe-1292.rss",
            "https://www.nasa.gov/news-release/feed/",
            "https://www.nist.gov/news-events/news/rss.xml",
            "https://www.noaa.gov/rss.xml");
        assertThat(catalog.rss()).extracting(FeedCatalog.Entry::language).containsExactly("vi", "vi", "vi", "vi", "en", "en", "en");
        assertThat(Jsoup.parse(get("/sources")).text())
            .contains("VnExpress", "Báo Thanh Niên", "Báo Dân trí", "Báo Nhân Dân", "NASA", "NIST", "NOAA")
            .doesNotContain("Bản tin mẫu");
    }

    @Test
    void savesUsesAndClearsLocalKeyWithoutRestartOrExposingIt() throws Exception {
        var initial = Jsoup.parse(get("/videos"));
        var password = initial.selectFirst("form[action='" + SAVE + "'] input[name=apiKey]");
        assertThat(password).isNotNull();
        assertThat(password.attr("type")).isEqualTo("password");
        assertThat(password.val()).isEmpty();
        assertThat(initial.select("form[action='/videos/sync'] #channel[disabled]")).hasSize(1);
        assertThat(post("/videos/sync", "channel=" + CHANNEL, true).statusCode()).isEqualTo(302);
        assertThat(stub.calls).isEmpty();
        assertThat(temp.resolve("youtube-api-key")).doesNotExist();

        assertThat(post(SAVE, "apiKey=" + encode(KEY), false).statusCode()).isEqualTo(403);
        assertThat(temp.resolve("youtube-api-key")).doesNotExist();
        assertKeyRedirect(post(SAVE, "apiKey=" + encode(INVALID), true));
        assertThat(get("/videos")).doesNotContain(INVALID);
        assertThat(temp.resolve("youtube-api-key")).doesNotExist();
        assertThat(stub.calls).isEmpty();

        assertKeyRedirect(post(SAVE, "apiKey=" + encode(KEY), true));
        var ready = Jsoup.parse(get("/videos"));
        assertThat(ready.select("form[action='/videos/sync'] #channel:not([disabled])")).hasSize(1);
        assertThat(ready.select("form[action='" + REMOVE + "']")).hasSize(1);
        assertThat(ready.select("input[name=apiKey]").val()).isEmpty();
        // A project key is not a grant to read the current Google user's subscriptions.
        assertThat(ready.select("#discover")).isEmpty();
        assertThat(get("/videos/discover")).contains("\"channels\":0", "\"clips\":[]");
        assertThat(temp.resolve("youtube-api-key")).isRegularFile();
        // A fresh key-store instance must read the same path, not just reuse an in-memory key.
        assertThat(new YouTubeApiKey(true, null, temp.resolve("youtube-api-key")).configured()).isTrue();
        assertThat(stub.calls).isEmpty();

        assertThat(post("/videos/sync", "channel=" + CHANNEL, true).statusCode()).isEqualTo(302);
        assertThat(stub.calls).extracting(Call::path).containsExactly(
            "/youtube/v3/channels", "/youtube/v3/playlistItems", "/youtube/v3/videos");
        assertThat(stub.calls).allSatisfy(call -> {
            assertThat(call.authorized()).isTrue();
            assertThat(call.keyInUri()).isFalse();
        });
        assertThat(get("/videos")).contains("Video kiểm thử API");
        assertThat(jdbc.sql("select video_id from youtube_metadata").query(String.class).list()).containsExactly(VIDEO);

        assertThat(post(REMOVE, "", false).statusCode()).isEqualTo(403);
        assertThat(temp.resolve("youtube-api-key")).isRegularFile();
        assertKeyRedirect(post(REMOVE, "", true));
        assertThat(temp.resolve("youtube-api-key")).doesNotExist();
        assertThat(Jsoup.parse(get("/videos")).select("form[action='/videos/sync'] #channel[disabled]")).hasSize(1);
        assertThat(post("/videos/sync", "channel=" + CHANNEL, true).statusCode()).isEqualTo(302);
        assertThat(stub.calls).hasSize(3);
        assertThat(jdbc.sql("select video_id from youtube_metadata").query(String.class).list()).containsExactly(VIDEO);
    }

    private void assertKeyRedirect(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(URI.create(response.headers().firstValue("Location").orElseThrow()).getPath()).isEqualTo("/videos");
    }

    private String get(String path) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).GET().build();
        var response = browser.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertNoKey(response);
        return response.body();
    }

    private HttpResponse<String> post(String path, String values, boolean withCsrf) throws Exception {
        String fields = values;
        if (withCsrf) {
            // The Sources form always has a token, regardless of Video configuration.
            String token = Jsoup.parse(get("/sources")).select("input[name=_csrf]").val();
            assertThat(token).isNotBlank();
            fields += "&_csrf=" + encode(token);
        }
        var request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(fields)).build();
        var response = browser.send(request, HttpResponse.BodyHandlers.ofString());
        assertNoKey(response);
        return response;
    }

    private static void assertNoKey(HttpResponse<String> response) {
        assertThat(response.body()).doesNotContain(KEY, INVALID);
        assertThat(response.headers().firstValue("Location").orElse("")).doesNotContain(KEY, INVALID);
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixtureConfig {
        @Bean ProviderStub providerStub(ObjectMapper json) { return new ProviderStub(json); }

        @Bean @Primary YouTubeClient stubClient(ObjectMapper json, YouTubeApiKey key, ProviderStub provider) {
            return new YouTubeClient(json, false, key::credential, provider, provider);
        }
    }

    private record Call(String path, boolean authorized, boolean keyInUri) {}

    private static final class ProviderStub implements YouTubeHttpTransport.Get {
        private final ObjectMapper json;
        private final List<Call> calls = java.util.Collections.synchronizedList(new ArrayList<>());

        private ProviderStub(ObjectMapper json) { this.json = json; }

        @Override
        public YouTubeHttpTransport.Response get(URI uri, String credential) {
            calls.add(new Call(uri.getPath(), KEY.equals(credential), uri.toString().contains(KEY)));
            var item = switch (uri.getPath()) {
                case "/youtube/v3/channels" -> Map.of("id", CHANNEL,
                    "snippet", Map.of("title", "Kênh kiểm thử"),
                    "contentDetails", Map.of("relatedPlaylists", Map.of("uploads", "UUabcdefghijklmnopqrstuv")));
                case "/youtube/v3/playlistItems" -> Map.of("contentDetails", Map.of("videoId", VIDEO));
                case "/youtube/v3/videos" -> Map.of("id", VIDEO, "status", Map.of("privacyStatus", "public"),
                    "snippet", Map.of("channelId", CHANNEL, "title", "Video kiểm thử API"));
                default -> throw new AssertionError("Unexpected YouTube API path: " + uri.getPath());
            };
            return new YouTubeHttpTransport.Response(200, json.writeValueAsBytes(Map.of("items", List.of(item))), null);
        }
    }
}
