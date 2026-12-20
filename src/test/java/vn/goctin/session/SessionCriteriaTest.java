package vn.goctin.session;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import vn.goctin.reader.*;
import vn.goctin.source.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:custom-session;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"demo","test"})
class SessionCriteriaTest {
    @Autowired FeedSync sync;
    @Autowired Subscriptions subscriptions;
    @Autowired ReaderRules rules;
    @Autowired ReaderFeed feed;
    @Autowired ReadingSessions sessions;
    @Autowired ItemStates states;

    @Test void previewAndStartRespectExplicitBlanksAndRecheckChanges() {
        sync.followAllAndSync();
        var ids = List.copyOf(subscriptions.followed());
        rules.replace("Java", "khuyến mãi");
        var all = new ReaderFeed.Criteria(6, ids, "", "");
        assertThat(feed.preview(all)).hasSize(4);
        var custom = new ReaderFeed.Criteria(6, ids, "JAVASCRIPT", "");
        var expected = feed.preview(custom);
        assertThat(expected).hasSize(1);
        assertThat(expected.getFirst().getTitle()).startsWith("JavaScript");
        var id = sessions.start(custom).orElseThrow();
        assertThat(sessions.start(all)).contains(id);
        assertThat(sessions.get(id).getCurrent().itemId()).isEqualTo(expected.getFirst().getId());
        sessions.end(id);
        states.set(expected.getFirst().getId(), "read", true);
        assertThat(sessions.start(custom)).isEmpty();
        subscriptions.set(ids.getFirst(), false);
        assertThat(sessions.start(all)).isEmpty();
        assertThat(rules.text(rules.rules(), "INCLUDE")).isEqualTo("Java");
        assertThat(rules.text(rules.rules(), "EXCLUDE")).isEqualTo("khuyến mãi");
    }
}
