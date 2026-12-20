package vn.goctin.video.youtube;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.jsoup.Jsoup;
import tools.jackson.databind.ObjectMapper;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:youtube-sync;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"test", "m4"})
@Import(YouTubeSyncTest.StubConfig.class)
class YouTubeSyncTest {
    private static final String CHANNEL = "UCabcdefghijklmnopqrstuv";
    private static final String OLD_PUBLIC = "oldPublic01";
    private static final String OLD_PRIVATE = "oldPrivate1";
    private static final String OLD_UNLISTED = "oldUnlist01";
    private static final String OLD_MISSING = "oldMissing1";
    private static final String NEW_PUBLIC = "newPublic01";

    @Value("${local.server.port}") int port;
    @Autowired Stub stub;
    @Autowired JdbcClient jdbc;

    private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test void refreshesOlderPublicVideoAndRemovesUnavailableVideosAfterSuccessfulLookup() throws Exception {
        stub.uploads(OLD_PUBLIC, OLD_PRIVATE, OLD_UNLISTED, OLD_MISSING);
        stub.items(video(OLD_PUBLIC, "public", "Cũ công khai"), video(OLD_PRIVATE, "public", "Sau đó riêng tư"),
            video(OLD_UNLISTED, "public", "Sau đó không công khai"), video(OLD_MISSING, "public", "Sau đó bị xóa"));
        sync();
        var originalIds = storedIds();
        assertThat(originalIds).containsExactlyInAnyOrder(OLD_PUBLIC, OLD_PRIVATE, OLD_UNLISTED, OLD_MISSING);
        long oldPublicRow = itemId(OLD_PUBLIC);
        long oldPrivateRow = itemId(OLD_PRIVATE);
        jdbc.sql("insert into user_item_state(profile_id,item_id,saved_at) values (1,:id,CURRENT_TIMESTAMP)")
            .param("id",oldPrivateRow).update();

        allowNextSync();
        stub.uploads(NEW_PUBLIC);
        stub.reply(503, Map.of());
        sync();
        assertThat(storedIds()).containsExactlyElementsOf(originalIds);
        assertThat(channelStatus()).contains("tạm thời không khả dụng");

        allowNextSync();
        stub.uploads(NEW_PUBLIC);
        stub.items(video(NEW_PUBLIC, "public", "Video mới"), video(OLD_PUBLIC, "public", "Cũ được làm mới"),
            video(OLD_PRIVATE, "private", ""), video(OLD_UNLISTED, "unlisted", ""));
        sync();

        assertThat(storedIds()).containsExactlyInAnyOrder(NEW_PUBLIC, OLD_PUBLIC);
        assertThat(itemId(OLD_PUBLIC)).isEqualTo(oldPublicRow);
        assertThat(jdbc.sql("select title from content_item where id=:id").param("id",oldPublicRow)
            .query(String.class).single()).isEqualTo("Cũ được làm mới");
        assertThat(jdbc.sql("select count(*) from user_item_state where item_id=:id").param("id",oldPrivateRow)
            .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("select count(*) from content_item where platform='YOUTUBE'").query(Long.class).single())
            .isEqualTo(2L);
        assertThat(stub.responses).isEmpty();
    }

    private void sync() throws Exception {
        var page = browser.send(HttpRequest.newBuilder(uri("/videos")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).isEqualTo(200);
        var token = Objects.requireNonNull(Jsoup.parse(page.body()).selectFirst("input[name=_csrf]")).val();
        var form = "channel=" + CHANNEL + "&_csrf=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        var request = HttpRequest.newBuilder(uri("/videos/sync"))
            .header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        assertThat(browser.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(302);
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }

    private List<String> storedIds() {
        return jdbc.sql("select video_id from youtube_metadata order by video_id").query(String.class).list();
    }

    private long itemId(String video) {
        return jdbc.sql("select item_id from youtube_metadata where video_id=:id").param("id",video).query(Long.class).single();
    }

    private String channelStatus() {
        return jdbc.sql("select status from youtube_channel where channel_id=:id").param("id",CHANNEL)
            .query(String.class).single();
    }

    private void allowNextSync() {
        jdbc.sql("update youtube_channel set next_attempt=null where channel_id=:id").param("id",CHANNEL).update();
    }

    private static Map<String,Object> video(String id, String privacy, String title) {
        return Map.of("id",id, "status",Map.of("privacyStatus",privacy),
            "snippet",Map.of("channelId",CHANNEL,"title",title));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StubConfig {
        @Bean Stub youtubeStub(ObjectMapper json) { return new Stub(json); }

        @Primary @Bean YouTubeClient stubClient(ObjectMapper json, Stub stub) {
            return new YouTubeClient(json, false, "synthetic-key", stub);
        }
    }

    private static final class Stub implements YouTubeHttpTransport.Get {
        private final ObjectMapper json;
        private final Queue<YouTubeHttpTransport.Response> responses = new ConcurrentLinkedQueue<>();

        private Stub(ObjectMapper json) { this.json = json; }

        void uploads(String... videoIds) {
            items(Map.of("id",CHANNEL, "snippet",Map.of("title","Kênh thử"),
                "contentDetails",Map.of("relatedPlaylists",Map.of("uploads","UUabcdefghijklmnopqrstuv"))));
            reply(200, Map.of("items",java.util.Arrays.stream(videoIds)
                .map(id -> Map.of("contentDetails",Map.of("videoId",id))).toList()));
        }

        @SafeVarargs
        final void items(Map<String,Object>... items) { reply(200, Map.of("items",List.of(items))); }

        void reply(int status, Map<String,Object> body) {
            responses.add(new YouTubeHttpTransport.Response(status, json.writeValueAsBytes(body), null));
        }

        @Override public YouTubeHttpTransport.Response get(URI uri, String key) { return responses.remove(); }
    }
}
