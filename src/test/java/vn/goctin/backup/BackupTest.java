package vn.goctin.backup;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.*;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.DriverManager;
import java.util.*;
import java.util.zip.*;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.datasource.url=jdbc:h2:mem:backup-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"demo", "test"})
class BackupTest {
    @TempDir static Path previews;
    @Value("${local.server.port}") int port;
    @Autowired BackupService backup;
    @Autowired JdbcTemplate jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.backup.preview-directory", () -> previews.toString());
    }

    @Test
    void rejectsBrokenArticleLinksEvenWithMatchingChecksumAndCounts() throws Exception {
        // Use a self-contained fixture; the original backup test uses a separate set of rows.
        var json = JsonMapper.builder().build();
        var data = (ObjectNode) json.readTree("""
                {
                  "source_target":[["1","demo-home","Mẫu","RSS","Trang chủ","classpath:demo/rss/home.xml","NEW",null,null,null]],
                  "content_item":[
                    ["1","NEWS","ARTICLE","key1",null,"Mẫu",null,"A",null,"https://example.org/a",null,null,"2026-12-15 00:00:00+00","2026-12-15 00:00:00+00","TRUE"],
                    ["2","NEWS","ARTICLE","key2",null,"Mẫu",null,"B",null,"https://example.org/b",null,null,"2026-12-15 00:00:00+00","2026-12-15 00:00:00+00","TRUE"]
                  ],
                  "item_source":[["10","1","1",null],["11","2","1",null]],
                  "rss_article_url":[["key1","1"],["key2","2"]],
                  "subscription":[], "filter_rule":[], "user_item_state":[],
                  "reading_session":[], "reading_session_item":[], "youtube_channel":[]
                }
                """);
        var noSource = data.deepCopy();
        ((ArrayNode) noSource.get("item_source")).remove(1);
        reject(json, noSource, "thiếu liên kết nguồn");
        var noUrl = data.deepCopy();
        ((ArrayNode) noUrl.get("rss_article_url")).remove(0);
        reject(json, noUrl, "thiếu khóa URL");
        var aliasOnly = data.deepCopy();
        ((ArrayNode) aliasOnly.get("rss_article_url").get(0)).set(0, json.getNodeFactory().stringNode("alias1"));
        reject(json, aliasOnly, "Khóa nhận diện bài RSS bị thiếu");
        var crossed = data.deepCopy();
        ((ArrayNode) crossed.get("rss_article_url").get(0)).set(1, json.getNodeFactory().stringNode("2"));
        ((ArrayNode) crossed.get("rss_article_url").get(1)).set(1, json.getNodeFactory().stringNode("1"));
        reject(json, crossed, "trỏ sang bài khác");
        var wrongMode = data.deepCopy();
        ((ArrayNode) wrongMode.get("source_target").get(0)).set(5, json.getNodeFactory().stringNode("https://example.org/rss"));
        reject(json, wrongMode, "chế độ");
    }

    private void reject(JsonMapper json, ObjectNode data, String reason) throws Exception {
        var payload = json.writeValueAsBytes(data);
        var manifest = json.createObjectNode().put("formatVersion", 1).put("applicationVersion", "0.1.0-SNAPSHOT")
                .put("schemaVersion", "6").put("profile", "demo").put("createdAt", "2026-12-15T00:00:00Z")
                .put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload)));
        var counts = manifest.putObject("counts");
        data.properties().forEach(entry -> counts.put(entry.getKey(), entry.getValue().size()));
        try (var before = Files.list(previews)) {
            long size = before.count();
            assertThatThrownBy(() -> backup.restore(zip(json.writeValueAsBytes(manifest), payload)))
                    .isInstanceOf(BackupFormatException.class).hasMessageContaining(reason);
            try (var after = Files.list(previews)) { assertThat(after.count()).isEqualTo(size); }
        }
    }

    @Test
    void exportsAndRestoresIntoNewDatabaseAndRejectsInvalidArchives() throws Exception {
        long before;
        try (var files = Files.list(previews)) { before = files.count(); }
        var now = "TIMESTAMP WITH TIME ZONE '2026-12-15 08:00:00+07:00'";
        jdbc.update("insert into content_item(id,platform,item_type,identity_key,publisher,title,original_url,first_seen,updated_at,available)"
                + " values (25,'NEWS','ARTICLE','test-rss','Nguồn','Bài đã lưu','https://example.org/article'," + now + "," + now + ",true)");
        jdbc.update("insert into item_source(item_id,source_id) select 25,id from source_target");
        jdbc.update("insert into rss_article_url values ('test-rss',25),('old-url',25)");
        jdbc.update("insert into subscription(profile_id,source_id) select 1,min(id) from source_target");
        jdbc.update("insert into filter_rule values (1,'INCLUDE','Tiếng Việt','tiếng việt')");
        jdbc.update("insert into reader_filter_scope(profile_id,scope) values (1,'YOUTUBE')");
        jdbc.update("insert into user_item_state values (1,25,null," + now + ")");
        jdbc.update("insert into reading_session values (31,1,1,'OPEN'," + now + ",null)");
        jdbc.update("insert into reading_session_item values (31,0,25,null,null)");
        jdbc.update("insert into youtube_channel(channel_id,status) values ('UC0000000000000000000000','OK')");
        var cover = "https://cdn.nhandan.vn/images/cover.jpg";
        jdbc.update("update content_item set cover_url=?, language='en' where id=25", cover);
        jdbc.update("insert into content_item(id,platform,item_type,identity_key,publisher,title,original_url,first_seen,updated_at,available)"
                + " values (26,'YOUTUBE','VIDEO','test-video','Kênh','Tên video','https://www.youtube.com/watch?v=demoVideo01',"
                + now + "," + now + ",true)");
        jdbc.update("insert into youtube_metadata(item_id,channel_id,video_id,verified_at) values (26,'UC0000000000000000000000','demoVideo01'," + now + ")");

        byte[] archive = backup.exportArchive();
        var entries = new LinkedHashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) entries.put(entry.getName(), zip.readAllBytes());
        }
        assertThat(new String(entries.get("data.json"), java.nio.charset.StandardCharsets.UTF_8))
                .contains("Tiếng Việt", "old-url", cover).doesNotContain("Tên video", "demoVideo01");
        var preview = backup.restore(archive);
        assertThat(preview.missingSourceCount()).isZero();
        assertThat(preview.listedMissingSourceKeys()).isEmpty();
        var restored = preview.database();
        assertThat(restored).isNotEqualTo(backup.restore(archive).database());
        assertThat(restored.getParent().resolve("READY")).exists();
        try (var connection = DriverManager.getConnection("jdbc:h2:file:" + restored + ";IFEXISTS=TRUE", "sa", "");
             var query = connection.createStatement()) {
            try (var row = query.executeQuery("select scope from reader_filter_scope where profile_id=1")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).isEqualTo("YOUTUBE");
            }
            try (var row = query.executeQuery("select cover_url,language from content_item where id=25")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).isEqualTo(cover);
                assertThat(row.getString(2)).isEqualTo("en");
            }
            try (var row = query.executeQuery("""
                    select count(*) from reading_session_item i
                    join user_item_state r on r.item_id=i.item_id
                    join rss_article_url a on a.item_id=i.item_id and a.url_key='old-url'
                    where i.session_id=31 and i.position=0 and i.action is null and r.saved_at is not null and r.read_at is null
                    """)) {
                assertThat(row.next()).isTrue();
                assertThat(row.getInt(1)).isEqualTo(1);
            }
            try (var row = query.executeQuery("select (select count(*) from content_item),"
                    + "(select count(*) from item_source),(select count(*) from subscription),"
                    + "(select count(*) from youtube_channel),(select count(*) from youtube_metadata)")) {
                assertThat(row.next()).isTrue();
                assertThat(List.of(row.getInt(1),row.getInt(2),row.getInt(3),row.getInt(4),row.getInt(5)))
                        .containsExactly(1,2,1,1,0);
            }
            query.executeUpdate("insert into reading_session(profile_id,status,created_at,finished_at)"
                    + " values (1,'ENDED'," + now + "," + now + ")");
            try (var row = query.executeQuery("select max(id) from reading_session")) {
                row.next();
                assertThat(row.getLong(1)).isGreaterThan(31);
            }
        }

        var json = JsonMapper.builder().build();
        var manifest = (ObjectNode) json.readTree(entries.get("manifest.json"));
        var data = (ObjectNode) json.readTree(entries.get("data.json"));
        assertThatThrownBy(() -> backup.restore(zip(entries.get("manifest.json"), "{}".getBytes())))
                .hasMessageContaining("Checksum");
        assertThat(manifest.get("formatVersion").asInt()).isEqualTo(2);
        assertThat(manifest.get("schemaVersion").asString()).isEqualTo("10");
        assertThat(data.has("subscription_video_choice")).isFalse();
        var v9 = manifest.deepCopy().put("schemaVersion", "9");
        var oldDb = backup.restore(zip(json.writeValueAsBytes(v9), entries.get("data.json"))).database();
        try (var c = DriverManager.getConnection("jdbc:h2:file:" + oldDb + ";IFEXISTS=TRUE", "sa", "");
             var s = c.createStatement();
             var row = s.executeQuery("select language from content_item where id=25")) {
            assertThat(row.next()).isTrue();
            assertThat(row.getString(1)).isEqualTo(data.get("content_item").get(0).get(16).asString());
        }
        var v8 = data.deepCopy();
        ((ArrayNode) v8.get("content_item").get(0)).remove(16);
        var v8Payload = json.writeValueAsBytes(v8);
        var v8Manifest = manifest.deepCopy().put("schemaVersion", "8")
                .put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(v8Payload)));
        var v8Database = backup.restore(zip(json.writeValueAsBytes(v8Manifest), v8Payload)).database();
        try (var connection = DriverManager.getConnection("jdbc:h2:file:" + v8Database + ";IFEXISTS=TRUE", "sa", "");
             var query = connection.createStatement();
             var row = query.executeQuery("select c.language,r.scope from content_item c cross join reader_filter_scope r where c.id=25")) {
            assertThat(row.next()).isTrue();
            assertThat(row.getString(1)).isEqualTo("vi");
            assertThat(row.getString(2)).isEqualTo("YOUTUBE");
        }
        var previousData = v8.deepCopy();
        previousData.remove("reader_filter_scope");
        var previousPayload = json.writeValueAsBytes(previousData);
        var previousManifest = manifest.deepCopy().put("schemaVersion", "6")
                .put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(previousPayload)));
        ((ObjectNode) previousManifest.get("counts")).remove("reader_filter_scope");
        var previousDatabase = backup.restore(zip(json.writeValueAsBytes(previousManifest), previousPayload)).database();
        try (var connection = DriverManager.getConnection("jdbc:h2:file:" + previousDatabase + ";IFEXISTS=TRUE", "sa", "");
             var query = connection.createStatement();
             var row = query.executeQuery("select cover_url from content_item where id=25")) {
            assertThat(row.next()).isTrue();
            assertThat(row.getString(1)).isEqualTo(cover);
        }
        var v7 = previousManifest.deepCopy().put("schemaVersion", "7");
        assertThat(backup.restore(zip(json.writeValueAsBytes(v7), previousPayload)).database()).isNotNull();
        var legacy = previousData.deepCopy();
        ((ArrayNode) legacy.get("content_item").get(0)).remove(15);
        byte[] legacyPayload = json.writeValueAsBytes(legacy);
        var legacyManifest = previousManifest.deepCopy().put("formatVersion", 1)
                .put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(legacyPayload)));
        for (var schema : List.of("5", "6", "7")) {
            legacyManifest.put("schemaVersion", schema);
            var legacyDatabase = backup.restore(zip(json.writeValueAsBytes(legacyManifest), legacyPayload)).database();
            try (var connection = DriverManager.getConnection("jdbc:h2:file:" + legacyDatabase + ";IFEXISTS=TRUE", "sa", "");
                 var query = connection.createStatement();
                 var row = query.executeQuery("select cover_url from content_item where id=25")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).isNull();
            }
        }
        manifest.put("schemaVersion", "11");
        assertThatThrownBy(() -> backup.restore(zip(json.writeValueAsBytes(manifest), entries.get("data.json"))))
                .hasMessageContaining("Phiên bản");
        manifest.put("schemaVersion", "10");
        manifest.put("profile", "normal");
        assertThatThrownBy(() -> backup.restore(zip(json.writeValueAsBytes(manifest), entries.get("data.json"))))
                .hasMessageContaining("chế độ");
        manifest.put("profile", "demo");
        var wrongLanguage = data.deepCopy();
        ((ArrayNode) wrongLanguage.get("content_item").get(0)).set(16, json.getNodeFactory().stringNode("xx"));
        byte[] wrongLanguagePayload = json.writeValueAsBytes(wrongLanguage);
        var wrongLanguageManifest = manifest.deepCopy().put("sha256",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(wrongLanguagePayload)));
        assertThatThrownBy(() -> backup.restore(zip(json.writeValueAsBytes(wrongLanguageManifest), wrongLanguagePayload)))
                .hasMessageContaining("Ngôn ngữ bài RSS");
        var badScope = data.deepCopy();
        ((ArrayNode) badScope.get("reader_filter_scope").get(0)).set(1, json.getNodeFactory().stringNode("ALL_VIDEO"));
        byte[] badScopePayload = json.writeValueAsBytes(badScope);
        var badScopeManifest = manifest.deepCopy().put("sha256",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(badScopePayload)));
        assertThatThrownBy(() -> backup.restore(zip(json.writeValueAsBytes(badScopeManifest), badScopePayload)))
                .hasMessageContaining("Phạm vi bộ lọc");
        var rows = (tools.jackson.databind.node.ArrayNode) data.get("reading_session_item").get(0);
        rows.set(3, json.getNodeFactory().stringNode("READ"));
        byte[] incomplete = json.writeValueAsBytes(data);
        manifest.put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(incomplete)));
        assertThatThrownBy(() -> backup.restore(zip(json.writeValueAsBytes(manifest), incomplete)))
                .hasMessageContaining("ràng buộc");
        rows.set(3, json.getNodeFactory().nullNode());
        rows.set(2, json.getNodeFactory().stringNode("999"));
        byte[] orphan = json.writeValueAsBytes(data);
        manifest.put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(orphan)));
        assertThatThrownBy(() -> backup.restore(zip(json.writeValueAsBytes(manifest), orphan)))
                .hasMessageContaining("ràng buộc");
        try (var files = Files.list(previews)) {
            assertThat(files.count()).isEqualTo(before + 9); // two additional valid V2 imports with schemas 7 and 9
        }
        assertThat(jdbc.queryForObject("select count(*) from content_item", Integer.class)).isEqualTo(2);
        jdbc.update("update reading_session_item set item_id=26 where session_id=31 and position=0");
        assertThatThrownBy(backup::exportArchive).isInstanceOf(BackupFormatException.class).hasMessageContaining("ràng buộc");
    }

    @Test
    void warnsAboutRetiredCatalogSourceButRestoresItsArticlesAndSubscription() throws Exception {
        var json = JsonMapper.builder().build();
        var data = (ObjectNode) json.readTree("""
                {
                  "source_target":[
                    ["1","retired-home","Tòa soạn mẫu","RSS","Trang cũ","classpath:demo/rss/retired.xml","OK",null,null,null],
                    ["2","demo-home","Bản tin mẫu","RSS","Trang chủ","classpath:demo/rss/home.xml","NEW",null,null,null]
                  ],
                  "content_item":[
                    ["1","NEWS","ARTICLE","history-key",null,"Tòa soạn mẫu",null,"Tin lịch sử",null,"https://example.org/old",null,null,"2026-12-15 00:00:00+00","2026-12-15 00:00:00+00","TRUE",null]
                  ],
                  "item_source":[["10","1","1","old-guid"]],
                  "rss_article_url":[["history-key","1"]],
                  "subscription":[["1","1","1"]], "filter_rule":[],
                  "user_item_state":[["1","1",null,"2026-12-15 00:00:00+00"]],
                  "reading_session":[], "reading_session_item":[], "youtube_channel":[]
                }
                """);
        var payload = json.writeValueAsBytes(data);
        var manifest = json.createObjectNode().put("formatVersion", 2).put("applicationVersion", "0.1.0-SNAPSHOT")
                .put("schemaVersion", "7").put("profile", "demo").put("createdAt", "2026-12-15T00:00:00Z")
                .put("sha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload)));
        var counts = manifest.putObject("counts");
        data.properties().forEach(entry -> counts.put(entry.getKey(), entry.getValue().size()));
        byte[] archive = zip(json.writeValueAsBytes(manifest), payload);

        var browser = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        var base = URI.create("http://127.0.0.1:" + port);
        var initial = browser.send(HttpRequest.newBuilder(base.resolve("/backup")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(initial.statusCode()).isEqualTo(200);
        var page = Jsoup.parse(initial.body());
        assertThat(page.select("#restore-source-warning")).isEmpty();
        String csrf = page.select("form[action=/backup/import] input[name=_csrf]").val();
        assertThat(csrf).isNotBlank();
        var body = new ByteArrayOutputStream();
        body.writeBytes(("--goctin-preview\r\nContent-Disposition: form-data; name=\"archive\"; "
                + "filename=\"backup.zip\"\r\nContent-Type: application/zip\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        body.writeBytes(archive);
        body.writeBytes("\r\n--goctin-preview--\r\n".getBytes(StandardCharsets.US_ASCII));
        var request = HttpRequest.newBuilder(base.resolve("/backup/import")).header("X-CSRF-TOKEN", csrf)
                .header("Content-Type", "multipart/form-data; boundary=goctin-preview")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        var response = browser.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        var restoredPage = Jsoup.parse(response.body());
        var warnings = restoredPage.select("#restore-source-warning");
        assertThat(warnings).hasSize(1);
        assertThat(warnings.text()).contains("1 nguồn RSS", "Không thể đồng bộ", "Bản tin", "Đọc sau");
        assertThat(warnings.select("li").eachText()).containsExactly("retired-home");
        var url = restoredPage.select("code").eachText().stream()
                .filter(line -> line.startsWith("--spring.datasource.url=")).findFirst().orElseThrow()
                .substring("--spring.datasource.url=".length());
        assertThat(url).startsWith("jdbc:h2:file:").contains(";IFEXISTS=TRUE");
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var query = connection.createStatement();
             var row = query.executeQuery("""
                     select c.title,c.available,s.locator,i.feed_id,su.profile_id,r.saved_at,a.url_key
                     from content_item c join item_source i on i.item_id=c.id join source_target s on s.id=i.source_id
                     join subscription su on su.source_id=s.id join user_item_state r on r.item_id=c.id
                     join rss_article_url a on a.item_id=c.id where s.catalog_key='retired-home'
                     """)) {
            assertThat(row.next()).isTrue();
            assertThat(row.getString(1)).isEqualTo("Tin lịch sử");
            assertThat(row.getBoolean(2)).isTrue();
            assertThat(row.getString(3)).isEqualTo("classpath:demo/rss/retired.xml");
            assertThat(row.getString(4)).isEqualTo("old-guid");
            assertThat(row.getLong(5)).isEqualTo(1L);
            assertThat(row.getObject(6)).isNotNull();
            assertThat(row.getString(7)).isEqualTo("history-key");
            assertThat(row.next()).isFalse();
        }
    }

    private static byte[] zip(byte[] manifest, byte[] payload) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(manifest);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("data.json"));
            zip.write(payload);
            zip.closeEntry();
        }
        return buffer.toByteArray();
    }
}
