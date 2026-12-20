package vn.goctin.backup;

import java.nio.file.*;
import java.sql.DriverManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:restore-large;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"demo", "test"})
class RestoreRehearsalTest {
    @TempDir static Path previews;
    @Autowired BackupService backup;
    @Autowired JdbcTemplate jdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("app.backup.preview-directory", () -> previews.toString());
    }

    @Test void restoresLargeLibraryAndPartialSessionWithoutChangingOriginal() throws Exception {
        jdbc.update("""
            insert into content_item(id,platform,item_type,identity_key,publisher,title,original_url,first_seen,updated_at,available)
            select x,'NEWS','ARTICLE','key-'||x,'Mẫu','Tiếng Việt '||x,'https://example.org/'||x,
                   current_timestamp,current_timestamp,true from system_range(1,15000)
            """);
        jdbc.update("insert into rss_article_url select identity_key,id from content_item");
        jdbc.update("insert into subscription(profile_id,source_id) select 1,min(id) from source_target");
        jdbc.update("""
            insert into item_source(item_id,source_id)
            select id,case when id=2 then (select max(id) from source_target)
                          else (select min(id) from source_target) end from content_item
            """);
        jdbc.update("insert into filter_rule values (1,'INCLUDE','Tiếng Việt','tiếng việt')");
        jdbc.update("insert into user_item_state values (1,1,current_timestamp,null),(1,2,null,current_timestamp)");
        jdbc.update("insert into reading_session values (1,1,1,'OPEN',current_timestamp,null)");
        jdbc.update("""
            insert into reading_session_item
            select 1,x-1,x,case x when 1 then 'READ' when 2 then 'SAVED' end,
                   case when x<=2 then current_timestamp end from system_range(1,5)
            """);
        long start = System.nanoTime();
        byte[] archive = backup.exportArchive();
        long exported = System.nanoTime();
        var preview = backup.restore(archive);
        assertThat(preview.missingSourceCount()).isZero();
        var db = preview.database();
        System.out.printf("Restore fixture 15000: %d bytes, export %d ms, restore %d ms%n",
                archive.length, (exported-start)/1000000, (System.nanoTime()-exported)/1000000);
        assertThat(db.resolveSibling("READY")).isRegularFile();
        try (var conn = DriverManager.getConnection("jdbc:h2:file:" + db + ";IFEXISTS=TRUE","sa","");
             var stmt = conn.createStatement();
             var row = stmt.executeQuery("""
                 select (select count(*) from content_item where first_seen is not null),
                        (select count(*) from rss_article_url),
                        (select count(*) from item_source i join subscription s on i.source_id=s.source_id),
                        (select phrase from filter_rule),
                        (select item_id from user_item_state where read_at is not null and saved_at is null),
                        (select item_id from user_item_state where saved_at is not null and read_at is null),
                        (select count(action) from reading_session_item),
                        (select min(position) from reading_session_item where action is null),
                        (select active_profile from reading_session)
                 """)) {
            assertThat(row.next()).isTrue();
            assertThat(row.getInt(1)).isEqualTo(15000);
            assertThat(row.getInt(2)).isEqualTo(15000);
            assertThat(row.getInt(3)).isEqualTo(14999);
            assertThat(row.getString(4)).isEqualTo("Tiếng Việt");
            assertThat(row.getInt(5)).isEqualTo(1);
            assertThat(row.getInt(6)).isEqualTo(2);
            assertThat(row.getInt(7)).isEqualTo(2);
            assertThat(row.getInt(8)).isEqualTo(2);
            assertThat(row.getInt(9)).isEqualTo(1);
        }
        assertThat(jdbc.queryForObject("select count(*) from content_item", Integer.class)).isEqualTo(15000);
    }
}
