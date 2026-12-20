package vn.goctin.video;

import vn.goctin.reader.ReaderRules;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.goctin.video.youtube.YouTubeClient;

import java.lang.management.ManagementFactory;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:video-library;DB_CLOSE_DELAY=-1",
    "GOCTIN_YOUTUBE_SYNC_ENABLED=false", "YOUTUBE_API_KEY="
})
@ActiveProfiles({"test", "m4"})
class VideoLibraryTest {
    @Value("${local.server.port}") int port;
    @Autowired VideoRepository videos;
    @Autowired VideoService service;
    @Autowired ReaderRules rules;
    @Autowired JdbcClient jdbc;
    @MockitoBean YouTubeClient client;
    private final HttpClient browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    @Test void allAvailableVideosAreReachableAndBrowsingDoesNotPurgeMetadata() throws Exception {
        var now = VideoWriter.now();
        var channel = "UCabcdefghijklmnopqrstuv";
        videos.recordAttempt(channel, now, null);
        // Most dates tie. #119 falls back to first_seen; #120 is old but freshly verified.
        for (int i = 1; i <= 123; i++) {
            var id = String.format(Locale.ROOT, "demo%07d", i);
            var published = i == 119 ? null : (i == 120 ? now.minusDays(90) : now);
            videos.upsert(channel, id, "Kênh thử", "Video " + i, null,
                "https://www.youtube.com/watch?v=" + id, published, "PT2M30S",
                i == 121 ? now.minusDays(30) : now);
        }
        jdbc.sql("update content_item set available=false where native_id='demo0000122'").update();
        var originalId = videos.itemId(channel, "demo0000001").orElseThrow();
        videos.upsert(channel, "demo0000001", "Kênh thử", "Video 1 cập nhật", null,
            "https://www.youtube.com/watch?v=demo0000001", now, "PT2M30S", now);
        assertThat(videos.itemId(channel, "demo0000001")).contains(originalId);
        var expected = jdbc.sql("""
            select id from content_item where platform='YOUTUBE'
            and native_id not in ('demo0000121', 'demo0000122')
            order by coalesce(published_at, first_seen) desc, id desc
            """).query(Long.class).list().stream().map(Object::toString).toList();

        var first = page("/videos");
        assertThat(first.select(".video-library .section-label").text()).contains("121 video");
        var seen = new ArrayList<String>();
        var nativeIds = new ArrayList<String>();
        var current = first;
        for (int index = 0; index <= 5; index++) {
            assertThat(cards(current)).hasSize(index == 5 ? 1 : 24);
            seen.addAll(cards(current));
            nativeIds.addAll(current.select("article[data-video-id]").eachAttr("data-player"));
            assertThat(current.select(".video-library .pager span").text()).isEqualTo("Trang " + (index + 1) + "/6");
            var previous = current.select(".video-library .pager a:not([rel=next])").eachAttr("href");
            if (index == 0) assertThat(previous).isEmpty();
            else assertThat(previous).containsExactly("/videos?page=" + (index - 1));
            var next = current.select("a[rel=next]");
            if (index < 5) {
                assertThat(next.eachAttr("href")).containsExactly("/videos?page=" + (index + 1));
                current = page(next.first().attr("href"));
            } else {
                assertThat(next).isEmpty();
            }
        }
        assertThat(seen).doesNotHaveDuplicates().containsExactlyElementsOf(expected);
        assertThat(nativeIds).hasSize(121).doesNotHaveDuplicates().startsWith("demo0000123", "demo0000119")
            .endsWith("demo0000120").doesNotContain("demo0000121", "demo0000122");
        assertThat(cards(page("/videos?page=-1"))).isEqualTo(cards(first));
        assertThat(cards(page("/videos?page=2147483647"))).isEqualTo(cards(current));
        var feed = page("/");
        assertThat(cards(feed)).isEqualTo(cards(first));
        assertThat(feed.select(".more-video").eachAttr("href")).containsExactly("/videos");
        assertThat(videos.videoIds(channel)).hasSize(123);

        // Exactly five full pages must not create an empty sixth one.
        jdbc.sql("update content_item set available=false where native_id='demo0000123'").update();
        var lastFull = page("/videos?page=5");
        assertThat(cards(lastFull)).containsExactlyElementsOf(expected.subList(97, 121));
        assertThat(lastFull.select(".video-library .pager span").text()).isEqualTo("Trang 5/5");
        assertThat(lastFull.select("a[rel=next]")).isEmpty();

        var other = "UC0000000000000000000000";
        videos.recordAttempt(other, now, null);
        videos.upsert(other, "other000001", "Kênh khác", "Video giữ lại", null,
            "https://www.youtube.com/watch?v=other000001", null, null, now);
        assertThat(remove(channel, null)).isEqualTo(403);
        assertThat(videos.videoIds(channel)).hasSize(123);
        var csrf = lastFull.selectFirst("form[action=/videos/remove] input[name=_csrf]").val();
        assertThat(remove(channel, csrf)).isEqualTo(302);
        var remaining = page("/videos?page=5");
        assertThat(remaining.select(".video-library .section-label").text()).contains("1 video");
        assertThat(remaining.select(".video-card h3").text()).isEqualTo("Video giữ lại");
        assertThat(remaining.select(".video-library .pager")).isEmpty();
        assertThat(videos.videoIds(channel)).isEmpty();
        assertThat(remove(other, remaining.selectFirst("form[action=/videos/remove] input[name=_csrf]").val()))
            .isEqualTo(302);
        var empty = page("/videos?page=5");
        assertThat(cards(empty)).isEmpty();
        assertThat(empty.select(".video-library .pager")).isEmpty();
        assertThat(empty.select(".video-library .empty").text()).contains("Chưa có video khả dụng");
    }

    @Test void youtubeScopeFiltersBeforePagingAndDoesNotRemoveVideos() throws Exception {
        var channel = "UC3333333333333333333333";
        var now = VideoWriter.now();
        videos.recordAttempt(channel, now, null);
        try {
            // Every item on the unfiltered first page is excluded. A post-page filter would return no cards.
            for (int i = 1; i <= 53; i++) {
                var id = String.format(Locale.ROOT, "test%07d", i);
                String title = i > 26 ? "#PuBg " + i : "PUBGMOBILE " + i;
                videos.upsert(channel, id, "Kênh thể thao", title, "PUBG trong mô tả",
                    "https://www.youtube.com/watch?v=" + id, now, "PT2M", now);
            }
            rules.replace("THỂ THAO", "pubg", ReaderRules.Scope.RSS);
            var unfiltered = page("/videos");
            assertThat(unfiltered.select(".video-library .section-label").text()).contains("53 video");
            assertThat(unfiltered.select(".video-card h3").text()).contains("#PuBg");

            // Include via publisher, exclude via title. Descriptions are not available in the OAuth feed.
            rules.replace("THỂ THAO", "pubg", ReaderRules.Scope.YOUTUBE);
            var first = page("/videos");
            assertThat(cards(first)).hasSize(24);
            assertThat(first.select(".video-library .section-label").text()).contains("26 video");
            assertThat(first.select(".video-library").text()).contains("đã ẩn 27 video");
            assertThat(first.select(".video-card h3").text()).contains("PUBGMOBILE").doesNotContain("#PuBg");
            assertThat(cards(page("/"))).isEqualTo(cards(first));
            var last = page("/videos?page=2147483647");
            assertThat(last.select(".video-library .pager span").text()).isEqualTo("Trang 2/2");
            assertThat(last.select("article[data-video-id]").eachAttr("data-player"))
                .containsExactly("test0000002", "test0000001");

            rules.replace("", "thể thao", ReaderRules.Scope.BOTH);
            var empty = page("/videos");
            assertThat(cards(empty)).isEmpty();
            assertThat(empty.select(".video-library .empty").text()).contains("đã ẩn 53 video")
                .doesNotContain("Chưa có video khả dụng");
            assertThat(page("/").select(".video-stream").text()).contains("bộ lọc").doesNotContain("Kết nối YouTube");
            assertThat(videos.videoIds(channel)).hasSize(53);
            rules.replace("", "thể thao", ReaderRules.Scope.RSS);
            assertThat(cards(page("/"))).isEqualTo(cards(unfiltered));
        } finally {
            rules.replace("", "", ReaderRules.Scope.RSS);
            service.remove(channel);
        }
    }

    @Test void retentionWaitsForManualRefreshAndPreservesTheRefreshedVideo() throws Exception {
        String channel = "UC1111111111111111111111", other = "UC2222222222222222222222";
        String video = "retained001", expired = "expired0001";
        var now = VideoWriter.now();
        var stale = now.minusDays(VideoWriter.RETENTION_DAYS + 1);
        String url = "https://www.youtube.com/watch?v=" + video;
        videos.recordAttempt(channel, stale, null);
        videos.recordAttempt(other, stale, null);
        videos.upsert(channel, video, "Kênh thử", "Bản cũ", null, url, stale, null, stale);
        videos.upsert(other, expired, "Kênh khác", "Hết hạn", null,
            "https://www.youtube.com/watch?v=" + expired, stale, null, stale);
        long itemId = videos.itemId(channel, video).orElseThrow();
        jdbc.sql("insert into user_item_state(profile_id,item_id,saved_at) values (1,:id,:now)")
            .param("id", itemId).param("now", now).update();

        var entered = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        when(client.configured()).thenReturn(true);
        when(client.fetch(channel, List.of(video))).thenAnswer(call -> {
            entered.countDown();
            assertThat(finish.await(20, TimeUnit.SECONDS)).as("Release stub YouTube response").isTrue();
            return new YouTubeClient.Snapshot(channel, "Kênh thử", List.of(
                new YouTubeClient.Video(video, "Bản mới", null, stale.toInstant(), null, null, url)), List.of());
        });
        var refresh = new FutureTask<>(() -> service.sync(channel));
        var purge = new FutureTask<>(() -> { service.purge(); return null; });
        var refreshThread = Thread.ofPlatform().name("video-refresh-test").daemon().unstarted(refresh);
        var purgeThread = Thread.ofPlatform().name("video-retention-test").daemon().unstarted(purge);
        refreshThread.start();
        try {
            assertThat(entered.await(10, TimeUnit.SECONDS)).as("Refresh reached stub with saved video ID").isTrue();
            purgeThread.start();
            assertThat(waitsForMonitor(purgeThread, refreshThread)).as("Purge waits on the refresh monitor").isTrue();
        } finally {
            finish.countDown();
            refreshThread.join(10_000);
            purgeThread.join(10_000);
        }
        assertThat(refresh.get(10, TimeUnit.SECONDS)).contains("1 video");
        purge.get(10, TimeUnit.SECONDS);
        assertThat(videos.itemId(channel, video)).contains(itemId);
        assertThat(videos.itemId(other, expired)).isEmpty();
        assertThat(jdbc.sql("select title from content_item where id=:id").param("id", itemId)
            .query(String.class).single()).isEqualTo("Bản mới");
        assertThat(jdbc.sql("select verified_at from youtube_metadata where item_id=:id").param("id", itemId)
            .query(OffsetDateTime.class).single()).isAfter(now.minusMinutes(1));
        assertThat(jdbc.sql("select count(*) from user_item_state where profile_id=1 and item_id=:id and saved_at is not null")
            .param("id", itemId).query(Long.class).single()).isEqualTo(1L);
        service.remove(channel);
        service.remove(other);
    }

    private static boolean waitsForMonitor(Thread waiter, Thread owner) throws InterruptedException {
        var threads = ManagementFactory.getThreadMXBean();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            var info = threads.getThreadInfo(waiter.threadId());
            if (info == null) return false;
            if (info.getThreadState() == Thread.State.BLOCKED && info.getLockOwnerId() == owner.threadId()) return true;
            Thread.sleep(5);
        }
        return false;
    }

    private int remove(String channel, String csrf) throws Exception {
        var form = "channel=" + channel + (csrf == null ? "" : "&_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/videos/remove"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        return browser.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private Document page(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build();
        var response = browser.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return Jsoup.parse(response.body());
    }

    private static List<String> cards(Document page) {
        return page.select("article[data-video-id]").eachAttr("data-video-id");
    }
}
