package vn.goctin.release;

import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static vn.goctin.release.ReleaseJar.check;

/** Verify two packaged JARs against different temporary libraries, never downgrade a user's database. */
@EnabledIfSystemProperty(named = "goctin.release.legacyJar", matches = ".+")
class ReleaseRestartTest {
    private static final String CATALOG = """
        --spring.application.json={"app":{"catalog":{"rss":[{"key":"bench-0","publisher":"Fixture",        "label":"Test","url":"https://example.invalid/test"}]}}}
        """.strip();
    @TempDir Path root;

    @Test void currentReleaseResumesASessionAndLegacyStillOpensItsOwnLibrary() throws Exception {
        var current = root.resolve("current");
        var legacy = root.resolve("legacy");
        var candidateJar = Path.of(System.getProperty("goctin.release.jar", "target/goc-tin-0.1.0-SNAPSHOT.jar"));
        var legacyJar = Path.of(System.getProperty("goctin.release.legacyJar"));
        var currentSha = ReleaseJar.install(candidateJar, current);
        var legacySha = ReleaseJar.install(legacyJar, legacy);
        check(!currentSha.equals(legacySha), "Supply a distinct, earlier JAR for the rollback check.");
        System.out.printf("Current JAR SHA-256 %s%nLegacy JAR SHA-256 %s%n", currentSha, legacySha);
        try (var app = ReleaseJar.start(legacy, true)) {
            assertThat(cards(app.post("/sources/start", Map.of()))).hasSize(4);
            app.post("/filters", Map.of("include", "JavaScript", "exclude", ""));
        }
        String source;
        try (var app = ReleaseJar.start(current, false, CATALOG)) {
            var sources = app.get("/sources").select("[data-source-id]").eachAttr("data-source-id");
            assertThat(sources).hasSize(1);
            source = sources.getFirst();
            app.post("/sources/" + source + "/follow", Map.of("following", "true"));
        }
        seed(current);
        List<String> preview;
        try (var app = ReleaseJar.start(current, false, CATALOG)) {
            assertThat(app.rejectedPost("/sessions", Map.of("size", "6"))).isEqualTo(403);
            app.post("/filters", Map.of("include", "không khớp", "exclude", ""));
            Map<String, String> custom = Map.of("size", "6", "sources", source, "include", "", "exclude", "");
            var form = new LinkedHashMap<>(custom);
            form.put("preview", "true");
            preview = app.post("/sessions", form).select("[data-preview-id]").eachAttr("data-preview-id");
            assertThat(preview).hasSize(6);
            var opened = app.post("/sessions", custom);
            var session = Objects.requireNonNull(opened.selectFirst("[data-session-id]")).attr("data-session-id");
            assertThat(opened.select("[data-current-id]").eachAttr("data-current-id"))
                .containsExactly(preview.getFirst());
            for (var position : List.of("0", "0", "1")) {
                app.post("/sessions/" + session + "/action", Map.of("position", position, "action", "READ"));
            }
            app.post("/sources/" + source + "/follow", Map.of("following", "false"));
            assertThat(cards(app.get("/"))).isEmpty();
            var archived = cards(app.get("/archive?q=pho+bien"));
            assertThat(archived).startsWith(preview.toArray(String[]::new));
        }
        try (var app = ReleaseJar.start(current, false, CATALOG)) {
            var session = app.get("/sessions");
            assertThat(session.text()).contains("2/6");
            assertThat(session.select("[data-current-id]").eachAttr("data-current-id")).containsExactly(preview.get(2));
        }
        try (var app = ReleaseJar.start(legacy, true)) {
            var original = app.get("/");
            assertThat(cards(original)).hasSize(1);
            assertThat(original.text()).contains("JavaScript");
        }
        assertUnsafeLibrariesRejected(current);
    }

    private static List<String> cards(Document page) {
        return page.select("article[data-item-id]").eachAttr("data-item-id");
    }

    private static void seed(Path work) throws Exception {
        var url = "jdbc:h2:file:" + work.resolve("normal").toAbsolutePath().toString().replace('\\', '/')
            + ";IFEXISTS=TRUE";
        try (var db = connectAfterShutdown(url); var sql = db.createStatement()) {
            check(sql.executeUpdate("""
                INSERT INTO content_item(id,platform,item_type,identity_key,publisher,title,excerpt,original_url,first_seen,updated_at,available)
                SELECT 1000000+x, 'NEWS','ARTICLE','bench-'||x,'Fixture',
                  'Bài phổ biến ' || x, 'Trích đoạn giả lập.',
                  'https://example.invalid/bench/'||x,
                  DATEADD('SECOND', x, TIMESTAMP '2026-01-01 00:00:00'), TIMESTAMP '2026-01-01 00:00:00', TRUE
                FROM SYSTEM_RANGE(1,25)
                """) == 25, "Synthetic article insert was incomplete.");
            check(sql.executeUpdate("""
                INSERT INTO item_source(item_id,source_id)
                SELECT id,(SELECT id FROM source_target WHERE catalog_key='bench-0') FROM content_item
                WHERE id BETWEEN 1000001 AND 1000025
                """) == 25, "Synthetic source links were incomplete.");
        }
    }


    private static Connection connectAfterShutdown(String url) throws Exception {
        var deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (true) {
            try {
                return DriverManager.getConnection(url, "sa", "");
            } catch (SQLException failure) {
                // Windows can still be releasing the previous JVM's file handles after Process.waitFor.
                if (failure.getErrorCode() != 90020 || System.nanoTime() >= deadline) throw failure;
                Thread.sleep(200);
            }
        }
    }

    private static void assertUnsafeLibrariesRejected(Path work) throws Exception {
        var path = work.resolve("isolated/demo/library-conflict/goctin.mv.db");
        Files.createDirectories(path.getParent());
        Files.writeString(path, "legacy", UTF_8);
        assertRefused(work, "--spring.profiles.active=demo,personal");
        assertRefused(work, "--spring.profiles.active=demo", "--app.library=conflict");
        assertThat(Files.readString(path, UTF_8)).isEqualTo("legacy");
    }

    private static void assertRefused(Path work, String... args) throws Exception {
        try (var result = ReleaseJar.launch(work, args)) {
            check(result.waitFor(Duration.ofSeconds(40)), "Invalid library configuration failed to exit.");
            assertThat(result.exitCode()).isNotZero();
            assertThat(result.rejectedLibrary()).isTrue();
        }
    }
}
