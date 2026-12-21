package vn.goctin.video.youtube;

import vn.goctin.reader.ReaderRules;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:youtube-personal;DB_CLOSE_DELAY=-1", "server.address=127.0.0.1",
        "app.sync.scheduled-enabled=false", "GOCTIN_YOUTUBE_SYNC_ENABLED=false"})
@ActiveProfiles("test")
@Import(YouTubeConnectionFlowTest.GoogleStub.class)
class YouTubeConnectionFlowTest {
    private static final String START = "/videos/oauth/start";
    private static final String CALLBACK = "/videos/oauth/callback";
    private static final String DISCONNECT = "/videos/oauth/disconnect";
    private static final String CODE = "4/0AValid";
    private static final String FIRST = "UCabcdefghijklmnopqrstuv";
    private static final String SECOND = "UC1234567890123456789012";

    @Value("${local.server.port}") int port;
    @MockitoBean YouTubeClient client;
    @Autowired OAuthFixture fixture;
    @Autowired ObjectMapper json;
    @Autowired ReaderRules rules;
    private final HttpClient browser = HttpClient.newBuilder()
            .cookieHandler(new CookieManager()).followRedirects(HttpClient.Redirect.NEVER).build();

    @Test void browserConnectsWithoutPublicKeyShowsBothChannelsAndDisconnectsWithoutRestart() throws Exception {
        when(client.fetchSubscribed(FIRST, List.of(), "fixture-access")).thenReturn(snapshot(FIRST, "video000001"));
        when(client.fetchSubscribed(SECOND, List.of(), "fixture-access")).thenReturn(snapshot(SECOND, "video000002"));
        var initial = Jsoup.parse(get("/videos"));
        assertThat(initial.select("form[action='" + START + "'] input[name=desktopClient]")).hasSize(1);
        assertThat(initial.select("#discover")).isEmpty();
        assertThat(start("").statusCode()).isEqualTo(403);
        assertThat(post("/videos/oauth/refresh", "").statusCode()).isEqualTo(403);
        assertThat(post(DISCONNECT, "").statusCode()).isEqualTo(403);
        assertThat(post("/videos/oauth/legacy", "").statusCode()).isEqualTo(403);
        assertBackToVideos(send(HttpRequest.newBuilder(uri(CALLBACK + "?code=unauthorized&state=missing")).GET()));
        assertThat(fixture.exchanges).isZero();

        var login = start(csrf(START));
        assertThat(login.statusCode()).isIn(302, 303);
        URI google = URI.create(login.headers().firstValue("Location").orElseThrow());
        assertThat(google.getHost()).isEqualTo("accounts.google.com");
        var params = OAuthFixture.query(google);
        assertThat(params.get("redirect_uri")).isEqualTo(uri(CALLBACK).toString());
        assertThat(params.get("scope")).isEqualTo(YouTubeOAuth.READ_ONLY);
        var state = URLEncoder.encode(params.get("state"), UTF_8);
        var callback = CALLBACK + "?code=" + URLEncoder.encode(CODE, UTF_8) + "&state=" + state;

        // Simulate Google's redirect into the same browser; never follow an external URL in this test.
        var accepted = send(HttpRequest.newBuilder(uri(callback)).GET());
        assertBackToVideos(accepted);
        assertThat(accepted.headers().firstValue("Referrer-Policy")).contains("no-referrer");
        var connected = Jsoup.parse(get("/videos"));
        assertThat(connected.select("#discover #channel-choice")).hasSize(1);
        assertThat(connected.select("form[action='" + DISCONNECT + "']")).hasSize(1);
        assertThat(connected.select("form[action='/videos/oauth/refresh']")).hasSize(1);
        assertThat(connected.select("script[src='/subscription-videos.js']")).hasSize(1);
        String feed = awaitLoadedFeed();
        assertThat(feed).contains(FIRST, SECOND, "video000001", "video000002");
        assertThat(json.readTree(feed).path("clips").size()).isEqualTo(2);
        assertThat(json.readTree(feed).path("channels").asInt()).isEqualTo(2);
        assertThat(json.readTree(feed).path("channelOptions").size()).isEqualTo(2);

        assertThat(connected.select("input[name=desktopClient]")).isEmpty();
        assertThat(connected.select("form[action='" + START + "'] button").text()).contains("Kết nối lại");
        String boundary = "savedClient";
        String body = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"_csrf\"\r\n\r\n"
                + csrf(START) + "\r\n--" + boundary + "--\r\n";
        var reconnect = send(HttpRequest.newBuilder(uri(START))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofString(body)));
        URI target = URI.create(reconnect.headers().firstValue("Location").orElseThrow());
        assertThat(target.getHost()).isEqualTo("accounts.google.com");
        assertThat(OAuthFixture.query(target).get("client_id")).isEqualTo(params.get("client_id"));
        assertThat(OAuthFixture.query(target).get("scope")).isEqualTo(YouTubeOAuth.READ_ONLY);
        assertThat(get("/videos/discover")).contains("video000001", "video000002");
        for (String route : List.of("/videos/sync", "/videos/remove", "/videos/api-key", "/videos/api-key/remove")) {
            assertThat(post(route, csrf(START)).statusCode()).as(route).isEqualTo(404);
        }
        verifyKeywordScopeWithoutChangingSubscriptions();
        var page = Jsoup.parse(get("/videos"));
        assertThat(page.select("#discover .clip")).hasSize(2);
        var ticket = page.select(".clip-panel").attr("data-ticket");
        assertThat(ticket).isNotBlank();
        assertThat(post("/videos/choices", "").statusCode()).isEqualTo(403);
        var draft = change("/preview", ticket, "later=video000001,missing0001&hidden=video000001");
        assertThat(draft.statusCode()).isEqualTo(200);
        assertThat(draft.body()).contains("Chủ thử", "Không đối chiếu được 1", "Bvideo000001");
        assertThat(change("/import", ticket, "selected=Bvideo000001&confirmed=true").statusCode()).isEqualTo(302);
        assertThat(Jsoup.parse(get("/videos?order=hidden")).select(".clip").text()).contains("Hiện lại", "Bỏ lưu");
        assertThat(change("", ticket, "video=video000001&action=show").statusCode()).isEqualTo(302);
        assertThat(Jsoup.parse(get("/videos/choices?order=later")).select(".clip")).hasSize(1);
        assertThat(change("", ticket, "video=video000001&action=remove").statusCode()).isEqualTo(302);
        assertThat(change("/import", ticket, "selected=Bvideo000001&confirmed=true").statusCode()).isEqualTo(302);
        assertThat(Jsoup.parse(get("/videos?order=later")).select(".clip")).isEmpty();
        assertThat(Jsoup.parse(get("/videos?order=hidden")).select(".clip")).isEmpty();
        assertThat(Jsoup.parse(get("/?q=PUBG")).select(".clip")).hasSize(2);

        if ("true".equals(System.getenv("GOCTIN_TEST_BROWSERS"))) {
            var check = new ProcessBuilder("python", "tools/browser-checks/check_video_choices.py", Integer.toString(port))
                .redirectErrorStream(true).start();
            try {
                assertThat(check.waitFor(100, TimeUnit.SECONDS)).isTrue();
                System.out.println(new String(check.getInputStream().readAllBytes(), UTF_8));
                assertThat(check.exitValue()).isZero();
            } finally {
                if (check.isAlive()) check.destroyForcibly();
            }
        }
        assertBackToVideos(post(DISCONNECT, csrf(DISCONNECT)));
        assertThat(Jsoup.parse(get("/videos")).select("#discover")).isEmpty();
        assertThat(get("/videos/discover")).doesNotContain(FIRST, SECOND, "video000001", "video000002");
        assertThat(fixture.load()).isNull();
    }

    private void verifyKeywordScopeWithoutChangingSubscriptions() throws Exception {
        rules.replace("thể thao", "pubg", ReaderRules.Scope.YOUTUBE);
        var filtered = json.readTree(get("/videos/discover"));
        assertThat(filtered.path("clips").size()).isEqualTo(1);
        assertThat(filtered.path("clips").get(0).path("id").asString()).isEqualTo("video000002");
        assertThat(filtered.path("channelOptions").size()).isEqualTo(2);

        rules.replace("", "thể thao", ReaderRules.Scope.BOTH);
        var empty = json.readTree(get("/videos/discover"));
        assertThat(empty.path("clips").size()).isZero();
        assertThat(empty.path("message").asString()).contains("bộ lọc");
        assertThat(empty.path("channels").asInt()).isEqualTo(2);
        assertThat(empty.path("channelOptions").size()).isEqualTo(2);

        rules.replace("", "thể thao", ReaderRules.Scope.RSS);
        assertThat(get("/videos/discover")).contains("video000001", "video000002");
        rules.replace("", "", ReaderRules.Scope.RSS);
    }

    private static YouTubeClient.Snapshot snapshot(String channel, String id) {
        String title = FIRST.equals(channel) ? "#PUBG" : "PUBGMOBILE";
        var clip = new YouTubeClient.Video(id, title, null, Instant.EPOCH, null, "PT2M", null);
        return new YouTubeClient.Snapshot(channel, FIRST.equals(channel) ? "Thể thao A" : "Thể thao B", List.of(clip), List.of());
    }

    private String awaitLoadedFeed() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        do {
            var body = get("/videos/discover");
            if (!json.readTree(body).path("loading").asBoolean()) return body;
            Thread.sleep(30);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("The synthetic feed never stopped loading");
    }

    private HttpResponse<String> change(String suffix, String ticket, String body) throws Exception {
        return send(HttpRequest.newBuilder(uri("/videos/choices" + suffix))
            .header("Content-Type", "application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(
                "_csrf=" + URLEncoder.encode(csrf("/videos/choices"), UTF_8) + "&ticket=" + ticket + "&" + body)));
    }

    private String csrf(String action) throws Exception {
        String token = Jsoup.parse(get("/videos")).select("form[action='" + action + "'] input[name=_csrf]").val();
        assertThat(token).isNotBlank();
        return token;
    }

    private HttpResponse<String> start(String csrf) throws Exception {
        String boundary = "goctinSyntheticForm";
        String body = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"_csrf\"\r\n\r\n" + csrf
                + "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"desktopClient\"; filename=\"fixture.json\""
                + "\r\nContent-Type: application/json\r\n\r\n" + OAuthFixture.CLIENT + "\r\n--" + boundary + "--\r\n";
        return send(HttpRequest.newBuilder(uri(START)).header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> post(String path, String csrf) throws Exception {
        return send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("_csrf=" + URLEncoder.encode(csrf, UTF_8))));
    }

    private String get(String path) throws Exception {
        var response = send(HttpRequest.newBuilder(uri(path)).GET());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        var res = browser.send(request.timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(res.headers().firstValue("Location").orElse("") + res.body()).doesNotContain(
                "test-secret", "fixture-access", "fixture-refresh", CODE, URLEncoder.encode(CODE, UTF_8));
        return res;
    }

    private static void assertBackToVideos(HttpResponse<String> response) {
        assertThat(response.statusCode()).isIn(302, 303);
        var target = URI.create(response.headers().firstValue("Location").orElseThrow());
        assertThat(target.getPath()).isEqualTo("/videos");
        assertThat(target.getQuery()).isNull();
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }

    @TestConfiguration(proxyBeanMethods = false)
    static class GoogleStub {
        @Bean OAuthFixture googleFixture() { return new OAuthFixture(); }
        @Bean @Primary YouTubeOAuth localConnection(ObjectMapper json, OAuthFixture fixture) {
            return new YouTubeOAuth(json, fixture, Clock.systemUTC(), fixture);
        }
    }
}
