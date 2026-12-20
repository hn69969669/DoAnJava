package vn.goctin.session;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.reader.ItemStates;
import vn.goctin.reader.ReaderRules;
import vn.goctin.session.ReadingSessions.Entry;
import vn.goctin.source.CatalogService;
import vn.goctin.source.FeedSync;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:reading-session-contract;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"demo", "test"})
@Transactional
class ReadingSessionsTest {
    @Autowired CatalogService catalog;
    @Autowired FeedSync sync;
    @Autowired ReadingSessions sessions;
    @Autowired ReaderRules rules;
    @Autowired ItemStates states;
    @Autowired JdbcClient jdbc;
    @Autowired EntityManager entityManager;

    @BeforeEach
    void loadTheTwoOfflineRssFixtures() {
        sync.followAllAndSync();
        entityManager.flush(); // Make the imported JPA changes visible to the JDBC session queries.
        // The article shared by the two feeds is one candidate, not two.
        assertThat(jdbc.sql("select count(*) from content_item").query(Long.class).single()).isEqualTo(4L);
        // The undated notice sorts by first_seen; pin it so the expected order survives any machine clock.
        assertThat(jdbc.sql("""
            update content_item set first_seen=:date
             where original_url='https://news.example.org/notice' and published_at is null
            """).param("date", OffsetDateTime.parse("2026-12-09T08:00:00Z")).update()).isEqualTo(1);
    }

    @Test
    void freezesArticlesAndOrderUntilTheNextSession() {
        long session = sessions.start(5).orElseThrow();
        var first = sessions.get(session);
        assertThat(first.entries()).extracting(Entry::title).containsExactly(
            "Thông báo lịch sinh hoạt câu lạc bộ",
            "Thực hành Java với dữ liệu RSS",
            "JavaScript cho trang đọc tin",
            "Khuyến mãi khóa Java");

        long newArticle = addNewArticle();
        rules.replace("Tin mới", "");

        assertThat(sessions.start(10)).contains(session);
        assertThat(sessions.get(session).entries()).isEqualTo(first.entries());
        assertThat(sessions.active()).contains(session);

        sessions.end(session);
        assertThat(sessions.get(session).status()).isEqualTo("ENDED");
        assertThat(sessions.get(session).getDone()).isZero();
        assertThat(sessions.active()).isEmpty();

        long nextSession = sessions.start(5).orElseThrow();
        assertThat(nextSession).isNotEqualTo(session);
        assertThat(sessions.get(nextSession).entries()).extracting(Entry::itemId).containsExactly(newArticle);
    }

    @Test
    void advancesOnePositionAtATimeWithoutMarkingSavedOrUnavailableArticlesRead() {
        long session = sessions.start(5).orElseThrow();
        var items = sessions.get(session).entries().stream().map(Entry::itemId).toList();
        long read = items.get(0);
        long saved = items.get(1);
        long unavailable = items.get(2);
        long skipped = items.get(3);

        sessions.act(session, 1, "READ");
        assertThat(sessions.get(session).getDone()).isZero();
        assertThat(states.states(items)).isEmpty();

        sessions.act(session, 0, "READ");
        sessions.act(session, 0, "SAVED"); // A replay of the previous form has no effect.
        assertThat(sessions.get(session).getDone()).isEqualTo(1L);
        assertThat(sessions.get(session).getCurrent().itemId()).isEqualTo(saved);

        sessions.act(session, 1, "SAVED");
        jdbc.sql("update content_item set available=false where id=:id").param("id", unavailable).update();
        sessions.act(session, 2, "READ"); // A form opened before the article disappeared.
        sessions.act(session, 3, "SKIPPED");

        var completed = sessions.get(session);
        assertThat(completed.status()).isEqualTo("COMPLETED");
        assertThat(completed.getDone()).isEqualTo(4L);
        assertThat(completed.getCurrent()).isNull();
        assertThat(completed.entries()).extracting(Entry::action)
            .containsExactly("READ", "SAVED", "UNAVAILABLE", "SKIPPED");
        assertThat(sessions.active()).isEmpty();
        assertThat(states.states(items)).hasSize(2)
            .containsEntry(read, new ItemStates.State(true, false))
            .containsEntry(saved, new ItemStates.State(false, true))
            .doesNotContainKeys(unavailable, skipped);
    }

    private long addNewArticle() {
        String key = "new-article-after-session";
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        jdbc.sql("""
            insert into content_item(platform,item_type,identity_key,publisher,title,original_url,
                                     published_at,first_seen,updated_at,available)
            values('NEWS','ARTICLE',:key,'Bản tin mẫu','Tin mới', 'https://news.example.org/session-new',
                   :published,:now,:now,true)
            """).param("key", key).param("published", now.plusDays(7)).param("now", now).update();
        long id = jdbc.sql("select id from content_item where identity_key=:key")
            .param("key", key).query(Long.class).single();
        jdbc.sql("insert into rss_article_url(url_key,item_id) values(:key,:id)")
            .param("key", key).param("id", id).update();
        jdbc.sql("insert into item_source(item_id,source_id) values(:id,:source)")
            .param("id", id).param("source", catalog.targets().getFirst().getId()).update();
        return id;
    }
}
