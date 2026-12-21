package vn.goctin.source;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import vn.goctin.content.*;
import vn.goctin.session.ReadingSessions;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.simple.JdbcClient;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:goctin-demo-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"demo", "test"})
class DemoReadingWorkflowTest {
    @Value("${local.server.port}") int port;
    @Autowired SourceRepository sources;
    @Autowired ContentRepository content;
    @Autowired ItemSourceRepository links;
    @Autowired ReadingSessions sessions;
    @Autowired JdbcClient jdbc;
    @Autowired FeedSync feedSync;
    @Autowired FeedImport importer;
    @MockitoSpyBean RssReader reader;

    private final HttpClient browser = HttpClient.newBuilder()
        .cookieHandler(new CookieManager()).build();

    @Test void followsSyncsTwiceKeepsHistoryWhenOneSourceFailsAndRejectsUnknownTargets() throws Exception {
        var technology = sources.findByCatalogKey("demo-technology").orElseThrow();
        var home = sources.findByCatalogKey("demo-home").orElseThrow();
        var list = get("/sources");
        assertThat(Jsoup.parse(list).select("article")).hasSize(2);
        assertThat(list).contains("Dữ liệu mô phỏng").doesNotContain("VnExpress");
        assertThat(Jsoup.parse(list).select("form[action=/sources/auto-refresh]")).isEmpty();
        assertThat(post("/sources/auto-refresh", "minutes=10", true)).isEqualTo(400);
        var firstRun = Jsoup.parse(get("/"));
        assertThat(firstRun.text()).contains("Chưa có bài");
        assertThat(firstRun.select("#interest-setup #interest-skip")).hasSize(1);
        assertThat(Jsoup.parse(get("/saved")).select("#interest-setup, #interest-skip")).isEmpty();
        assertThat(post("/sources/" + technology.getId() + "/follow", "following=true", false)).isEqualTo(403);
        assertThat(post("/sources/99999/follow", "following=true", true)).isEqualTo(404);
        assertThat(post("/sources/sync", "id=99999", true)).isEqualTo(404);
        follow(technology, true);
        follow(technology, true);
        follow(home, true);
        sync();
        verifyArticles();
        verifyBackgroundSync(technology, home);
        sync();
        verifyArticles();

        var oldTechnology = sources.findById(technology.getId()).orElseThrow().getLastSuccess();
        var oldHome = sources.findById(home.getId()).orElseThrow().getLastSuccess();
        doThrow(new IOException("RSS mẫu lỗi")).when(reader).fetch(argThat(e -> e != null && e.key().equals("demo-technology")));
        sync();
        verifyArticles();
        list = get("/sources");
        assertThat(list).contains("1 nguồn, 1 nguồn lỗi", "RSS mẫu lỗi");
        assertThat(sources.findById(technology.getId()).orElseThrow().getLastSuccess()).isEqualTo(oldTechnology);
        assertThat(sources.findById(home.getId()).orElseThrow().getLastSuccess()).isAfter(oldHome);

        follow(home, false);
        assertThat(Jsoup.parse(get("/")).select("article")).hasSize(3);
        follow(technology, false);
        assertThat(Jsoup.parse(get("/")).select("article")).isEmpty();
        assertThat(content.count()).isEqualTo(4);
        assertThat(links.count()).isEqualTo(5);
        verifyRulesStatesSessionsAndVideo(technology, home);
        verifySavedExclusionsAcrossPages(technology, home);
        verifyFilterScopes();
    }

    private void verifySavedExclusionsAcrossPages(SourceTarget technology, SourceTarget home) throws Exception {
        // No match on the newest page. The 21 older matches must span two excluded-only pages.
        var rows = IntStream.rangeClosed(0, 41).mapToObj(i -> {
            var url = URI.create("https://news.example.org/preview-" + i);
            String title = switch (i) {
                case 0 -> "Giải đấu mùa đông";
                case 41 -> "Giải đấu PUBGMOBILE";
                default -> i <= 20 ? "Giải đấu PUBG Mobile " + i : "Thời tiết " + i;
            };
            return new RssReader.Item(RssReader.urlKey(url), "preview-" + i, url.toString(), title,
                i == 0 ? "Lịch thi đấu #PuBg hôm nay" : null, null, Instant.EPOCH.plusSeconds(i));
        }).toList();
        assertThat(importer.persist(technology.getId(), new RssReader.Batch(rows, 0, rows.size()))).isTrue();
        assertThat(importer.persist(home.getId(), new RssReader.Batch(List.of(rows.getFirst()), 0, 1))).isTrue();
        var saved = submit("/filters", "include=" + encode("Giải đấu") + "&exclude=pubg", true);
        assertThat(saved.statusCode()).isEqualTo(302);
        assertThat(saved.headers().firstValue("Location").orElseThrow()).endsWith("/filters?view=excluded");

        var feed = Jsoup.parse(get("/")).select(".story-list article");
        assertThat(feed.select("h3").eachText()).containsExactly("Giải đấu PUBGMOBILE");
        var all = Jsoup.parse(get("/filters"));
        assertThat(all.select(".preview-card").text()).contains("Thời tiết").doesNotContain("khớp từ loại trừ");
        assertThat(all.select("a[href*='view=excluded']")).isNotEmpty();

        var first = Jsoup.parse(get("/filters?view=excluded"));
        var matches = first.select(".preview-card");
        assertThat(matches).hasSize(20);
        assertThat(matches.select("[data-retained=false]").eachText()).hasSize(20)
            .allSatisfy(text -> assertThat(text).contains("PUBG Mobile", "Tiêu đề khớp từ loại trừ: pubg"));
        var next = first.selectFirst("a[href*='view=excluded'][href*='page=1']");
        assertThat(next).isNotNull();
        var last = Jsoup.parse(get(next.attr("href")));
        assertThat(last.select(".preview-card").eachText()).singleElement().satisfies(text ->
            assertThat(text).contains("Giải đấu mùa đông", "Lịch thi đấu #PuBg hôm nay", "Trích đoạn khớp từ loại trừ: pubg"));
        assertThat(last.select("a[href*='page=2']")).isEmpty();
    }

    private void verifyFilterScopes() throws Exception {
        assertThat(post("/videos/sync", "", true)).isEqualTo(302);
        var exclusions = "exclude=" + encode("pubg\ncông nghệ");
        assertThat(post("/filters", exclusions + "&scope=RSS", true)).isEqualTo(302);
        assertFilterScope("RSS", false, true);

        assertThat(post("/filters", exclusions + "&scope=YOUTUBE", true)).isEqualTo(302);
        assertFilterScope("YOUTUBE", true, false);
        var youtubePreview = Jsoup.parse(get("/filters?view=excluded"));
        assertThat(youtubePreview.select("#preview-heading, .preview-card")).isEmpty();
        assertThat(youtubePreview.select("main a[href^=/videos]")).isNotEmpty();

        assertThat(post("/filters", exclusions + "&scope=BOTH", true)).isEqualTo(302);
        assertFilterScope("BOTH", false, false);

        assertThat(post("/filters", "include=unrelated&exclude=new&scope=INVALID", true)).isEqualTo(302);
        var invalid = Jsoup.parse(get("/filters"));
        assertThat(invalid.select("[role=alert]").text()).contains("Bộ lọc trước đó vẫn được giữ.");
        assertThat(invalid.select("[data-filter-group=INCLUDE] button")).isEmpty();
        assertThat(invalid.select("[data-filter-group=EXCLUDE] button").eachAttr("value"))
            .containsExactlyInAnyOrder("pubg", "công nghệ");
        assertFilterScope("BOTH", false, false);

        assertThat(post("/filters", "scope=BOTH", true)).isEqualTo(302);
        var disabled = Jsoup.parse(get("/filters"));
        assertThat(disabled.select("#active-filters[data-active=false]")).hasSize(1);
        assertThat(disabled.select("[data-filter-group] button")).isEmpty();
        assertThat(disabled.select(".notice[role=status]").text()).contains("Đã tắt bộ lọc từ khóa.");
        assertFilterScope("BOTH", true, true);

        // Older forms do not send scope. They must remain RSS-only even after switching scope.
        assertThat(post("/filters", exclusions, true)).isEqualTo(302);
        assertFilterScope("RSS", false, true);
    }

    private void assertFilterScope(String scope, boolean rssHasPubg, boolean videoHasTech) throws Exception {
        var filters = Jsoup.parse(get("/filters"));
        assertThat(filters.select("input[name=scope][checked]").eachAttr("value")).containsExactly(scope);

        var headlines = Jsoup.parse(get("/?q=" + encode("Giải đấu"))).select(".story-list article h3").eachText();
        assertThat(headlines).contains("Giải đấu PUBGMOBILE");
        if (rssHasPubg) assertThat(headlines).contains("Giải đấu PUBG Mobile 20");
        else assertThat(headlines).containsExactly("Giải đấu PUBGMOBILE");

        for (var path : List.of("/", "/videos")) {
            var videoTitles = Jsoup.parse(get(path)).select("article[data-video-id] h3").eachText();
            if (videoHasTech) assertThat(videoTitles)
                .containsExactlyInAnyOrder("Tổng hợp nguồn theo chủ đề", "Bản tin công nghệ minh họa");
            else assertThat(videoTitles).containsExactly("Tổng hợp nguồn theo chủ đề");
        }
    }

    @Test void servesHistoryHelpAndAppearanceFromThePackagedInterface() throws Exception {
        var history = Jsoup.parse(get("/lich-su"));
        assertThat(history.select("a[aria-current=page][href=/lich-su]")).hasSize(1);
        assertThat(history.select(".site-header").first().attr("data-app-mode")).isEqualTo("demo");
        assertThat(history.select("script[src=/reading-history-store.js]")).hasSize(1);
        assertThat(history.select("script[src=/reading-history-page.js]")).hasSize(1);
        var help = Jsoup.parse(get("/huong-dan"));
        assertThat(help.select("a[aria-current=page][href=/huong-dan]")).hasSize(1);
        assertThat(help.select("[data-open-appearance]")).isNotEmpty();
        assertThat(help.select("link[href=/appearance.css]")).hasSize(1);
        assertThat(get("/reading-history-store.js")).contains("GocTinHistory");
        assertThat(get("/youtube-playback-history.js")).contains("GocTinVideoHistory");
        assertThat(get("/appearance.js")).contains("GocTinAppearance");
    }

    private void verifyBackgroundSync(SourceTarget technology, SourceTarget home) throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var homeBefore = sources.findById(home.getId()).orElseThrow().getLastSuccess();
        doAnswer(call -> {
            entered.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IOException("Fixture hết thời gian chờ.");
            return call.callRealMethod();
        }).when(reader).fetch(argThat(e -> e != null && e.key().equals("demo-technology")));

        try {
            assertThat(post("/sources/sync", "background=true", false)).isEqualTo(403);
            assertThat(post("/sources/refresh-home", "", false)).isEqualTo(403);
            var refresh = Jsoup.parse(get("/?q=JAVA&source=" + technology.getId()))
                .selectFirst("form[action=/sources/refresh-home]");
            assertThat(refresh).isNotNull();
            assertThat(refresh.text()).contains("Cập nhật RSS ngay");
            var started = submit("/sources/refresh-home", "q=JAVA&source=" + technology.getId(), true);
            assertThat(started.statusCode()).isEqualTo(302);
            var location = URI.create(started.headers().firstValue("Location").orElseThrow());
            assertThat(location.getPath()).isEqualTo("/");
            assertThat(location.getQuery()).contains("q=JAVA", "source=" + technology.getId());
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(get("/sources/progress")).contains("\"running\":true", "Công nghệ");
            assertThat(Jsoup.parse(get("/sources")).select("[data-sync-running=true]")).hasSize(1);
            var loading = Jsoup.parse(get("/"));
            assertThat(loading.select("[data-sync-running=true]")).hasSize(1);
            assertThat(loading.select("form[action=/sources/refresh-home] button[disabled]")).hasSize(1);
            assertThat(feedSync.sync(null)).contains("Đang có lượt đồng bộ");
            follow(home, false);
        } finally {
            release.countDown();
        }

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (feedSync.status().running() && System.nanoTime() < deadline) Thread.sleep(25);
        assertThat(feedSync.status().running()).isFalse();
        assertThat(get("/sources/progress")).contains("\"running\":false", "Bỏ qua 1 nguồn đã bỏ theo dõi");
        assertThat(get("/")).contains("Bỏ qua 1 nguồn đã bỏ theo dõi");
        assertThat(sources.findById(home.getId()).orElseThrow().getLastSuccess()).isEqualTo(homeBefore);
        doCallRealMethod().when(reader).fetch(argThat(e -> e != null && e.key().equals("demo-technology")));
        follow(home, true);
    }

    private void verifyRulesStatesSessionsAndVideo(SourceTarget technology, SourceTarget home) throws Exception {
        follow(technology, true);
        follow(home, true);
        var initialFilters = Jsoup.parse(get("/filters"));
        assertThat(initialFilters.select("#active-filters[data-active=false]")).hasSize(1);
        assertThat(initialFilters.select("#filter-scope input[type=radio][name=scope]").eachAttr("value"))
            .containsExactlyInAnyOrder("RSS", "YOUTUBE", "BOTH");
        assertThat(initialFilters.select("#suggestions")).hasSize(1);
        assertThat(initialFilters.select("input[name=scope][checked]").eachAttr("value")).containsExactly("RSS");
        assertThat(post("/filters", "include=JAVA&exclude=" + encode("khuyến mãi"), true)).isEqualTo(302);
        var storedFilters = Jsoup.parse(get("/filters?view=excluded"));
        assertThat(storedFilters.select("#active-filters[data-active=true]").text()).contains("Đang áp dụng");
        assertThat(storedFilters.select("[data-filter-group=INCLUDE] button").eachAttr("value")).containsExactly("JAVA");
        assertThat(storedFilters.select("[data-filter-group=EXCLUDE] button").eachAttr("value")).containsExactly("khuyến mãi");
        assertThat(storedFilters.select(".notice[role=status]").text()).contains("Đã lưu và áp dụng bộ lọc");
        var filteredHome = Jsoup.parse(get("/"));
        assertThat(filteredHome.select("#interest-setup, #interest-skip")).isEmpty();
        var filtered = filteredHome.select("article");
        assertThat(filtered).hasSize(1);
        assertThat(filtered.first().text()).contains("Thực hành Java với dữ liệu RSS", "Tiêu đề khớp");
        var preview = Jsoup.parse(get("/filters")).select("article");
        assertThat(preview).hasSize(4);
        assertThat(preview.select("[data-retained=false]").eachText()).anyMatch(t -> t.contains("khớp từ loại trừ"));
        var id = filtered.first().attr("data-item-id");
        var tooLong = "x".repeat(121);
        assertThat(post("/filters", "include=" + tooLong, true)).isEqualTo(302);
        var invalid = Jsoup.parse(get("/filters"));
        assertThat(invalid.select("[role=alert]").text()).contains("Bộ lọc trước đó vẫn được giữ.");
        assertThat(invalid.select("#include").val()).isEqualTo(tooLong);
        assertThat(invalid.select("[data-filter-group=INCLUDE] button").eachAttr("value")).containsExactly("JAVA");
        assertThat(invalid.select("[data-filter-group=EXCLUDE] button").eachAttr("value")).containsExactly("khuyến mãi");
        assertThat(Jsoup.parse(get("/")).select("article").eachAttr("data-item-id")).containsExactly(id);
        assertThat(post("/filters/remove", "type=EXCLUDE&phrase=" + encode("khuyến mãi"), false)).isEqualTo(403);
        assertThat(post("/filters/remove", "type=BAD&phrase=JAVA", true)).isEqualTo(302);
        assertThat(get("/filters")).contains("Từ khóa cần bỏ không hợp lệ.");
        assertThat(post("/filters/remove", "type=EXCLUDE&phrase=" + encode("KHUYẾN MÃI"), true)).isEqualTo(302);
        var removed = Jsoup.parse(get("/filters"));
        assertThat(removed.select(".notice[role=status]").text()).contains("Đã bỏ từ khóa");
        assertThat(removed.select("[data-filter-group=INCLUDE] button").eachAttr("value")).containsExactly("JAVA");
        assertThat(removed.select("[data-filter-group=EXCLUDE] button")).isEmpty();
        assertThat(Jsoup.parse(get("/")).select("article[data-item-id]").text()).contains("Khuyến mãi khóa Java");
        assertThat(post("/filters", "include=JAVA&exclude=" + encode("khuyến mãi"), true)).isEqualTo(302);
        assertThat(get("/filters?view=excluded")).contains("Đã lưu và áp dụng bộ lọc từ khóa.");
        var search = Jsoup.parse(get("/?q=THUC+HANH&source=" + technology.getId()));
        assertThat(search.select("article[data-item-id]").eachAttr("data-item-id")).containsExactly(id);
        assertThat(search.select("article form input[name=view]").eachAttr("value")).containsOnly("feed");
        assertThat(search.select("nav a[href=/archive]")).isEmpty();
        assertThat(search.select("nav a[href=/lich-su]")).hasSize(1);
        assertThat(browser.send(HttpRequest.newBuilder(uri("/archive")).GET().build(),
            HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
        var href = search.select("a.headline[data-read]").attr("href");
        assertThat(href).startsWith("/items/" + id + "/read?").contains("source=" + technology.getId());
        var reading = Jsoup.parse(get(href));
        assertThat(reading.select(".article-body").text()).contains("Trong buổi thực hành");
        assertThat(reading.select("figure figcaption").text()).contains("Góc Tin");
        assertThat(reading.select("main form [name=q]").eachAttr("value")).containsOnly("THUC HANH");
        var panel = Jsoup.parse(get("/items/" + id + "/reader-fragment")).selectFirst("[data-reader-id]");
        assertThat(panel).isNotNull();
        assertThat(panel.attr("data-article-language")).isEqualTo("vi");
        assertThat(panel.select(".article-body").text()).contains("Trong buổi thực hành");
        assertThat(panel.select("[data-reader-original]")).isEmpty();
        assertThat(panel.outerHtml()).doesNotContain("https://example.org/");
        assertThat(post("/items/" + id + "/state", "field=saved&value=true", false)).isEqualTo(403);
        assertThat(post("/items/" + id + "/state", "field=bad&value=true", true)).isEqualTo(400);
        assertThat(post("/items/" + id + "/state", "field=saved&value=true", true)).isEqualTo(302);
        assertThat(get(href)).contains("Đánh dấu đã đọc", "Bỏ lưu");
        var searchedState = submit("/items/" + id + "/state",
            "field=read&value=true&view=feed&q=THUC+HANH&page=1&source=" + technology.getId(), true);
        assertThat(searchedState.statusCode()).isEqualTo(302);
        var returnTo = URI.create(searchedState.headers().firstValue("Location").orElseThrow());
        assertThat(returnTo.getPath()).isEqualTo("/");
        assertThat(returnTo.getQuery()).contains("q=THUC", "page=1", "source=" + technology.getId());
        assertThat(post("/items/" + id + "/state", "field=saved&value=true", true)).isEqualTo(302);
        assertThat(post("/items/" + id + "/state", "field=read&value=true", true)).isEqualTo(302);
        follow(technology, false);
        follow(home, false);
        assertThat(get("/saved")).contains("Thực hành Java với dữ liệu RSS", "Bỏ lưu", "Đánh dấu chưa đọc");
        assertThat(Jsoup.parse(get("/?q=THUC+HANH")).select("article[data-item-id]")).isEmpty();
        assertThat(get("/items/" + id + "/body")).contains("Trong buổi thực hành");
        assertThat(post("/items/" + id + "/state", "field=read&value=false", true)).isEqualTo(302);
        assertThat(get("/saved")).contains("Bỏ lưu", "Đánh dấu đã đọc");
        assertThat(post("/sessions", "size=21", true)).isEqualTo(400);
        assertThat(post("/sessions/99999/end", "", true)).isEqualTo(404);
        assertThat(post("/sessions", "size=5", true)).isEqualTo(302);
        assertThat(sessions.active()).isEmpty();

        follow(technology, true);
        follow(home, true);
        assertThat(post("/filters", "", true)).isEqualTo(302);
        var disabled = Jsoup.parse(get("/filters"));
        assertThat(disabled.select("#active-filters[data-active=false]").text()).contains("Chưa bật");
        assertThat(disabled.select(".notice[role=status]").text()).contains("Đã tắt bộ lọc từ khóa.");
        assertThat(get("/sessions")).contains("Bắt đầu phiên");
        assertThat(post("/sessions", "size=5", true)).isEqualTo(302);
        long session = sessions.active().orElseThrow();
        var before = sessions.get(session);
        var positions = before.entries().stream().map(ReadingSessions.Entry::itemId).toList();
        assertThat(positions).hasSize(4);
        var url = URI.create("https://news.example.org/new-during-session");
        var added = new RssReader.Item(RssReader.urlKey(url), "extra-home", url.toString(),
            "Bài mới giữa phiên", null, null, Instant.now());
        doReturn(new RssReader.Batch(List.of(added),0,1)).when(reader).fetch(argThat(e -> e != null && e.key().equals("demo-home")));
        sync();
        assertThat(Jsoup.parse(get("/")).select("article")).hasSize(5);
        assertThat(sessions.get(session).entries().stream().map(ReadingSessions.Entry::itemId).toList()).isEqualTo(positions);
        assertThat(post("/sessions", "size=20", true)).isEqualTo(302);
        assertThat(sessions.active()).contains(session);
        assertThat(post("/filters", "include=abcdefgh", true)).isEqualTo(302);
        assertThat(sessions.get(session).entries().stream().map(ReadingSessions.Entry::itemId).toList()).isEqualTo(positions);
        assertThat(get("/sessions/" + session)).contains("Đã xử lý 0/4");
        assertThat(post("/sessions/" + session + "/action", "position=0&action=READ", true)).isEqualTo(302);
        assertThat(post("/sessions/" + session + "/action", "position=0&action=READ", true)).isEqualTo(302);
        assertThat(get("/sessions/" + session)).contains("Đã xử lý 1/4");
        assertThat(post("/sessions/" + session + "/action", "position=1&action=SAVED", true)).isEqualTo(302);
        assertThat(post("/sessions/" + session + "/action", "position=2&action=SKIPPED", true)).isEqualTo(302);
        assertThat(post("/sessions/" + session + "/action", "position=3&action=SKIPPED", true)).isEqualTo(302);
        assertThat(sessions.active()).isEmpty();
        assertThat(get("/sessions/" + session)).contains("Đã xử lý 4/4", "Đã hoàn thành phiên");
        assertThat(post("/filters", "", true)).isEqualTo(302);
        assertThat(post("/sessions", "size=10", true)).isEqualTo(302);
        long next = sessions.active().orElseThrow();
        assertThat(post("/sessions/" + next + "/end", "", true)).isEqualTo(302);
        assertThat(get("/sessions/" + next)).contains("Phiên đã kết thúc sớm");

        var demoVideos = get("/videos");
        assertThat(demoVideos).contains("Không gọi YouTube");
        assertThat(Jsoup.parse(demoVideos).select("input[name=apiKey], form[action^='/videos/api-key']")).isEmpty();
        assertThat(Jsoup.parse(demoVideos).select("#youtube-personal, #discover, form[action^='/videos/oauth/']")).isEmpty();
        assertThat(post("/videos/api-key", "apiKey=test_demo_youtube_key_12345", true)).isEqualTo(302);
        assertThat(get("/videos")).doesNotContain("test_demo_youtube_key_12345");
        assertThat(post("/videos/sync", "", true)).isEqualTo(302);
        assertThat(get("/videos/discover")).contains("\"clips\":[]");
        assertThat(get("/?q=thuc%20hanh")).contains("Thực hành Java").doesNotContain("Khuyến mãi khóa Java");
        var mixed = Jsoup.parse(get("/"));
        assertThat(mixed.select("[data-mode]")).hasSize(3);
        assertThat(mixed.select("article[data-video-id]")).hasSize(2);
        assertThat(mixed.select("iframe, [data-player]")).isEmpty();
        var videoIds = Jsoup.parse(get("/videos")).select("article[data-video-id]").eachAttr("data-video-id");
        assertThat(videoIds).hasSize(2);
        assertThat(post("/videos/sync", "", true)).isEqualTo(302);
        var refreshed = get("/videos");
        assertThat(refreshed).contains("Đã cập nhật 2 video.").doesNotContain("Nguồn đang chờ");
        assertThat(Jsoup.parse(refreshed).select("article[data-video-id]").eachAttr("data-video-id"))
            .containsExactlyElementsOf(videoIds);
        jdbc.sql("update youtube_metadata set verified_at=DATEADD('DAY', -30, CURRENT_TIMESTAMP)").update();
        assertThat(Jsoup.parse(get("/videos")).select("article[data-video-id]")).isEmpty();
        assertThat(post("/videos/remove", "channel=ignored", true)).isEqualTo(302);
        assertThat(jdbc.sql("select count(*) from youtube_metadata").query(Long.class).single()).isZero();
        assertThat(Jsoup.parse(get("/videos")).select("article[data-video-id]")).isEmpty();
        assertThat(get("/sources")).contains("Chưa xác minh RSS", "Chờ phê duyệt API", "Chưa cấu hình quyền và ngân sách");
    }

    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    private void verifyArticles() throws Exception {
        assertThat(content.count()).isEqualTo(4);
        assertThat(links.count()).isEqualTo(5);
        var articles = Jsoup.parse(get("/")).select("article");
        assertThat(articles).hasSize(4);
        assertThat(articles.select("h3").eachText()).containsOnlyOnce("Thực hành Java với dữ liệu RSS");
        assertThat(articles.stream().filter(a -> a.text().contains("Thực hành Java với dữ liệu RSS")).findFirst().orElseThrow().text())
            .contains("Bản tin mẫu · Công nghệ", "Bản tin mẫu · Trang chủ", "Bài mẫu về Java và đồng bộ dữ liệu.");
    }

    private void follow(SourceTarget source, boolean following) throws Exception {
        assertThat(post("/sources/" + source.getId() + "/follow", "following=" + following, true)).isEqualTo(302);
    }

    private void sync() throws Exception {
        assertThat(post("/sources/sync", "", true)).isEqualTo(302);
    }

    @Test void staleFormReturnsVietnameseRecoveryWithoutReflectingValuesOrResubmitting() throws Exception {
        var response = browser.send(HttpRequest.newBuilder(uri("/filters"))
                .header("Accept", "text/html")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("include=discardThisDraft&_csrf=invalidFixture"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).doesNotContain("discardThisDraft", "invalidFixture", "Whitelabel", ";jsessionid=");
        var view = Jsoup.parse(response.body());
        assertThat(view.title()).contains("Yêu cầu bị từ chối");
        assertThat(view.select("main").text()).contains("thử lại");
        assertThat(view.select("main a[href=/filters]")).hasSize(1);
        assertThat(view.select("form[method=post]")).isEmpty();
        assertThat(get("/filters")).doesNotContain("discardThisDraft");
    }

    private String get(String path) throws Exception {
        var response = browser.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    private int post(String path, String values, boolean csrf) throws Exception {
        return submit(path, values, csrf).statusCode();
    }

    private HttpResponse<Void> submit(String path, String values, boolean csrf) throws Exception {
        var data = values;
        if (csrf) {
            var token = Objects.requireNonNull(Jsoup.parse(get("/sources")).selectFirst("input[name=_csrf]")).val();
            data += "&_csrf=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        }
        return browser.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(data)).build(), HttpResponse.BodyHandlers.discarding());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
}
