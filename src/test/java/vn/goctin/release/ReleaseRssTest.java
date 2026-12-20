package vn.goctin.release;

import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static vn.goctin.release.ReleaseJar.check;

/** Opt-in public RSS acceptance. CI and the default offline suite do not contact publishers. */
@EnabledIfSystemProperty(named = "goctin.release.liveRss", matches = "true|catalog")
class ReleaseRssTest {
    @TempDir Path work;

    @Test void eachPublicSourceSyncsTwiceWithoutLosingArticleIdentity() throws Exception {
        var jar = Path.of(System.getProperty("goctin.release.jar", "target/goc-tin-0.1.0-SNAPSHOT.jar"));
        System.out.println("Góc Tin JAR SHA-256 " + ReleaseJar.install(jar, work));
        var failed = new ArrayList<String>();
        try (var app = ReleaseJar.start(work, false)) {
            var sources = app.get("/sources").select("article[data-source-id]");
            check(sources.select("h3").eachText().size() == 7
                && Set.copyOf(sources.select("h3").eachText())
                    .equals(Set.of("VnExpress", "Báo Thanh Niên", "Báo Dân trí", "Báo Nhân Dân", "NASA", "NIST", "NOAA")),
                "Expected seven configured public RSS sources.");
            if ("catalog".equals(System.getProperty("goctin.release.liveRss"))) {
                System.out.println("PASS offline: packaged normal catalog has seven RSS sources; no feeds contacted.");
                return;
            }
            for (var source : sources) {
                String id = source.attr("data-source-id");
                String name = Objects.requireNonNull(source.selectFirst("h3")).text();
                try {
                    verifySource(app, id, name);
                } catch (Exception | AssertionError failure) {
                    failed.add(name + ": " + failure.getClass().getSimpleName() + " (" + failure.getMessage() + ")");
                }
            }
        }
        check(failed.isEmpty(), "Unverified public RSS: " + failed);
    }

    private static void verifySource(ReleaseJar app, String id, String name) throws Exception {
        app.post("/sources/" + id + "/follow", Map.of("following", "true"));
        var samples = new ArrayList<Map<String, String>>();
        for (int attempt = 0; attempt < 2; attempt++) {
            var result = app.post("/sources/sync", Map.of("id", id));
            check(result.text().contains("1 nguồn, 0 nguồn lỗi"), "Sync " + (attempt + 1) + " did not succeed.");
            samples.add(stories(app::get, id));
        }
        var old = samples.getFirst();
        var newer = samples.getLast();
        var common = new LinkedHashSet<>(old.keySet());
        common.retainAll(newer.keySet());
        check(!common.isEmpty() && common.stream().allMatch(url -> old.get(url).equals(newer.get(url))),
            "No shared articles or their IDs changed.");
        var sample = newer.entrySet().iterator().next();
        var article = app.get("/items/" + sample.getValue() + "/read?source=" + id);
        var paragraphs = article.select(".article-body p").size();
        var fallback = article.text().contains("Chỉ có thông tin từ RSS");
        check(article.select("a[href]").eachAttr("href").contains(sample.getKey()), "Original article link is missing.");
        check(paragraphs > 0 || fallback, "No article body or RSS-only explanation.");
        System.out.printf("PASS %s: %s, shared=%d, paragraphs=%d, RSS fallback=%s%n", name,
            List.of(old.size(), newer.size()), common.size(), paragraphs, fallback);
    }

    @FunctionalInterface
    interface PageReader { Document get(String path) throws Exception; }

    static Map<String, String> stories(PageReader pages, String id) throws Exception {
        Map<String, String> items = new LinkedHashMap<>();
        Set<String> ids = new LinkedHashSet<>();
        for (int page = 0; page < 100; page++) {
            var listing = pages.get("/?source=" + id + "&page=" + page);
            for (var card : listing.select("article[data-item-id]")) {
                String item = card.attr("data-item-id");
                String original = Objects.requireNonNull(card.selectFirst("a.original[href]"), "Original link").attr("href");
                String reading = Objects.requireNonNull(card.selectFirst("a.headline[href]"), "Reading link").attr("href");
                var reader = "/items/" + item + "/read";
                check(reading.equals(reader) || reading.startsWith(reader + "?"), "Incorrect reading URL.");
                check(!original.isBlank() && items.putIfAbsent(original, item) == null && ids.add(item),
                    "Duplicate article on a source page.");
            }
            if (listing.select("nav.pager a").stream().noneMatch(link -> "Sau →".equals(link.text()))) return items;
        }
        throw new IllegalStateException("Source pagination exceeded the acceptance limit.");
    }
}
