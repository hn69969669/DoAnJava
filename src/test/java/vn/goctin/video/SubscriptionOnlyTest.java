package vn.goctin.video;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.context.ApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:legacy-hidden;DB_CLOSE_DELAY=-1",
    "app.youtube.public-sync-enabled=true", "GOCTIN_YOUTUBE_SYNC_ENABLED=false"})
@ActiveProfiles("test")
class SubscriptionOnlyTest {
    @org.springframework.beans.factory.annotation.Value("${local.server.port}") int port;
    @Autowired VideoRepository repository;
    @Autowired ApplicationContext context;

    @Test void oldPublicRecordsArePreservedButNeverOffered() throws Exception {
        var now = VideoWriter.now();
        String id = "UCabcdefghijklmnopqrstuv";
        repository.recordAttempt(id, now, null);
        repository.upsert(id, "video000001", "Old publisher", "Legacy title", null,
                "https://www.youtube.com/watch?v=video000001", now, "PT2M", now);
        assertThat(context.getBeansOfType(PublicVideoController.class)).isEmpty();
        assertThat(context.getBeansOfType(ScheduledPublicVideos.class)).isEmpty();
        assertThat(context.getBeansOfType(VideoRetention.class)).isEmpty();
        for (String path : List.of("/", "/videos?page=0", "/huong-dan")) {
            var page = org.jsoup.Jsoup.connect("http://127.0.0.1:" + port + path).get();
            assertThat(page.text()).doesNotContain("Legacy title", "Old publisher", "Channel ID", "API key", "khóa API");
            assertThat(page.select("#video-library, #manage-channels, #youtube-url, [name=apiKey], [data-video-id]")).isEmpty();
        }
        assertThat(repository.itemId(id, "video000001")).isPresent();
    }
}
