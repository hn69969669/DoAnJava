package vn.goctin.source;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.*;
import static org.assertj.core.api.Assertions.assertThat;

class H2UpgradeTest {
    @Test void appliesOnlyV2ThroughV10ToExistingV1File(@TempDir Path folder) throws Exception {
        var url="jdbc:h2:file:"+folder.resolve("from-v1").toAbsolutePath()+";WRITE_DELAY=0";
        assertThat(Flyway.configure().dataSource(url,"sa","").target("1").load().migrate().migrationsExecuted)
            .isEqualTo(1);
        try (var conn=DriverManager.getConnection(url,"sa",""); var s=conn.createStatement()) {
            s.executeUpdate("""
                insert into source_target(catalog_key,publisher,connector,label,locator,status)
                values('alpha','Nguồn A','RSS','A','fixture-a','OK'),('beta','Nguồn B','RSS','B','fixture-b','OK')
                """);
            s.executeUpdate("insert into subscription(profile_id,source_id) values(1,1),(1,2)");
            for (int i=1;i<=4;i++) {
                try (var ps=conn.prepareStatement("""
                    insert into content_item(platform,item_type,identity_key,publisher,title,original_url,first_seen,updated_at,available)
                    values('NEWS','ARTICLE',?,'Mẫu',?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,true)
                    """)) {
                    ps.setString(1,"qa-"+i); ps.setString(2,"Bài "+i); ps.setString(3,"https://example.org/"+i);
                    ps.executeUpdate();
                }
            }
            s.executeUpdate("insert into item_source(item_id,source_id) values(1,1),(1,2),(2,1),(3,2),(4,2)");
        }
        var flyway=Flyway.configure().dataSource(url,"sa","").load();
        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(9);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("10");
        try (var conn=DriverManager.getConnection(url,"sa",""); var s=conn.createStatement()) {
            assertThat(count(s,"content_item")).isEqualTo(4);
            assertThat(count(s,"item_source")).isEqualTo(5);
            assertThat(count(s,"source_target")).isEqualTo(2);
            assertThat(count(s,"subscription")).isEqualTo(2);
            assertThat(count(s,"filter_rule")).isZero();
            assertThat(count(s,"reader_filter_scope")).isZero();
            assertThat(count(s,"reading_session")).isZero();
            assertThat(count(s,"youtube_metadata")).isZero();
            assertThat(count(s,"rss_article_url")).isEqualTo(4);
            try (var rows = s.executeQuery("select distinct language from content_item")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("vi");
                assertThat(rows.next()).isFalse();
            }
        }
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test void backfillsOnlyArticleUrlsAndKeepsSavedArticlesInExistingV4File(@TempDir Path folder) throws Exception {
        var url = "jdbc:h2:file:" + folder.resolve("from-v4").toAbsolutePath() + ";WRITE_DELAY=0";
        Flyway.configure().dataSource(url,"sa","").target("4").load().migrate();
        try (var conn = DriverManager.getConnection(url,"sa",""); var s = conn.createStatement()) {
            s.executeUpdate("""
                insert into content_item(id,platform,item_type,identity_key,publisher,title,original_url,first_seen,updated_at,available)
                values (10,'NEWS','ARTICLE','rss-key','Mẫu','Bài đã lưu','https://example.org/old',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,true),
                       (11,'YOUTUBE','VIDEO','YOUTUBE:sample','Mẫu','Video','https://example.org/video',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,true)
                """);
            s.executeUpdate("insert into user_item_state(profile_id,item_id,saved_at) values(1,10,CURRENT_TIMESTAMP)");
        }

        assertThat(Flyway.configure().dataSource(url,"sa","").load().migrate().migrationsExecuted).isEqualTo(6);

        try (var conn = DriverManager.getConnection(url,"sa",""); var s = conn.createStatement();
             var saved = s.executeQuery("""
                 select u.url_key, u.item_id from rss_article_url u
                 join user_item_state s on s.item_id = u.item_id where s.saved_at is not null
                 """)) {
            assertThat(saved.next()).isTrue();
            assertThat(saved.getString("url_key")).isEqualTo("rss-key");
            assertThat(saved.getLong("item_id")).isEqualTo(10);
            assertThat(saved.next()).isFalse();
            assertThat(count(s,"rss_article_url")).isEqualTo(1);
            assertThat(count(s,"content_item")).isEqualTo(2);
        }
    }

    @Test void indexesExistingV6ArticlesAndRetainsTheirCovers(@TempDir Path folder) throws Exception {
        var url = "jdbc:h2:file:" + folder.resolve("from-v6").toAbsolutePath() + ";WRITE_DELAY=0";
        Flyway.configure().dataSource(url, "sa", "").target("6").load().migrate();
        try (var conn = DriverManager.getConnection(url, "sa", ""); var s = conn.createStatement()) {
            s.executeUpdate("""
                insert into content_item(id,platform,item_type,identity_key,publisher,title,original_url,
                                         cover_url,published_at,first_seen,updated_at,available)
                values (11,'NEWS','ARTICLE','with-date','Mẫu','Có ngày','https://example.org/a',
                        'https://cdn.nhandan.vn/a.jpg',TIMESTAMP WITH TIME ZONE '2026-12-01 00:00:00Z',
                        TIMESTAMP WITH TIME ZONE '2026-12-16 00:00:00Z',CURRENT_TIMESTAMP,true),
                       (12,'NEWS','ARTICLE','without-date','Mẫu','Thiếu ngày','https://example.org/b',
                        null,null,TIMESTAMP WITH TIME ZONE '2026-12-02 00:00:00Z',CURRENT_TIMESTAMP,true)
                """);
        }
        assertThat(Flyway.configure().dataSource(url, "sa", "").load().migrate().migrationsExecuted).isEqualTo(4);
        try (var conn = DriverManager.getConnection(url, "sa", ""); var s = conn.createStatement();
             var rows = s.executeQuery("select id,cover_url from content_item order by feed_time desc,id desc")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getLong(1)).isEqualTo(12L);
            assertThat(rows.next()).isTrue();
            assertThat(rows.getLong(1)).isEqualTo(11L);
            assertThat(rows.getString(2)).isEqualTo("https://cdn.nhandan.vn/a.jpg");
        }
    }

    @Test void keepsSavedKeywordsWhenAddingScopeToV7(@TempDir Path folder) throws Exception {
        var url = "jdbc:h2:file:" + folder.resolve("from-v7").toAbsolutePath() + ";WRITE_DELAY=0";
        Flyway.configure().dataSource(url, "sa", "").target("7").load().migrate();
        try (var conn = DriverManager.getConnection(url, "sa", ""); var s = conn.createStatement()) {
            s.executeUpdate("insert into filter_rule values (1,'EXCLUDE','PUBG','pubg')");
        }
        assertThat(Flyway.configure().dataSource(url, "sa", "").load().migrate().migrationsExecuted).isEqualTo(3);
        try (var conn = DriverManager.getConnection(url, "sa", ""); var s = conn.createStatement()) {
            assertThat(count(s, "filter_rule")).isEqualTo(1);
            assertThat(count(s, "reader_filter_scope")).isZero();
            try (var row = s.executeQuery("select phrase, normalized from filter_rule where rule_type='EXCLUDE'")) {
                assertThat(row.next()).isTrue();
                assertThat(row.getString(1)).isEqualTo("PUBG");
                assertThat(row.getString(2)).isEqualTo("pubg");
            }
        }
    }

    @Test void verifiedV9CopyRetainsBookmarksScopeAndOpenSession(@TempDir Path folder) throws Exception {
        String url = "jdbc:h2:file:" + folder.resolve("old").toAbsolutePath();
        Flyway.configure().dataSource(url,"sa","").target("9").load().migrate();
        try (var connection = DriverManager.getConnection(url,"sa",""); var s = connection.createStatement()) {
            s.executeUpdate("""
                insert into content_item(id,platform,item_type,identity_key,publisher,title,original_url,first_seen,updated_at,available,language)
                values(7,'NEWS','ARTICLE','old','Test','Saved','https://example.org/a',current_timestamp,current_timestamp,true,'en')
                """);
            s.executeUpdate("insert into user_item_state(profile_id,item_id,saved_at) values(1,7,current_timestamp)");
            s.executeUpdate("insert into filter_rule values(1,'INCLUDE','Java','java')");
            s.executeUpdate("insert into reader_filter_scope values(1,'BOTH')");
            s.executeUpdate("insert into reading_session(id,profile_id,active_profile,status,created_at) values(1,1,1,'OPEN',current_timestamp)");
            s.executeUpdate("insert into reading_session_item(session_id,position,item_id) values(1,0,7)");
        }
        var current = Flyway.configure().dataSource(url,"sa","").load();
        var safe = new vn.goctin.backup.BeforeUpgrade();
        safe.migrate(current);
        safe.migrate(current);
        assertThat(current.info().current().getVersion().getVersion()).isEqualTo("10");
        Path restored = folder.resolve("restored");
        try (var files = java.nio.file.Files.list(folder)) {
            var copies = files.filter(f -> f.toString().endsWith(".zip")).toList();
            assertThat(copies).hasSize(1);
            try (var zip = new java.util.zip.ZipInputStream(java.nio.file.Files.newInputStream(copies.getFirst()))) {
                assertThat(zip.getNextEntry().getName()).endsWith(".mv.db");
                java.nio.file.Files.copy(zip, folder.resolve("restored.mv.db"));
            }
        }
        for (String db : java.util.List.of(url, "jdbc:h2:file:" + restored)) {
            try (var c = DriverManager.getConnection(db + ";IFEXISTS=TRUE", "sa", ""); var s = c.createStatement()) {
                assertThat(count(s,"user_item_state where item_id=7 and saved_at is not null")).isOne();
                assertThat(count(s,"reading_session_item where position=0 and item_id=7")).isOne();
                assertThat(count(s,"filter_rule where phrase='Java'")).isOne();
                assertThat(count(s,"reader_filter_scope where scope='BOTH'")).isOne();
                assertThat(count(s,"content_item where language='en'")).isOne();
                if (db.equals(url)) assertThat(count(s, "subscription_video_choice")).isZero();
            }
        }
    }

    private long count(Statement s,String name) throws SQLException {
        try (var rs=s.executeQuery("select count(*) from "+name)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
