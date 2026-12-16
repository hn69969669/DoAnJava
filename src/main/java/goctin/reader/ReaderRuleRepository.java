package goctin.reader;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ReaderRuleRepository {
    record Phrase(String type, String text, String normalized) {}

    private final JdbcClient jdbc;

    ReaderRuleRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    List<Phrase> findAll() {
        return jdbc.sql("select rule_type, phrase, normalized from filter_rule where profile_id=1 order by rule_type, normalized")
            .query((rs, row) -> new Phrase(rs.getString(1), rs.getString(2), rs.getString(3))).list();
    }

    void clear() {
        jdbc.sql("delete from filter_rule where profile_id=1").update();
    }

    boolean remove(String type, String normalized) {
        return jdbc.sql("delete from filter_rule where profile_id=1 and rule_type=:type and normalized=:norm")
            .param("type", type).param("norm", normalized).update() == 1;
    }

    void insert(String type, Map<String, String> phrases) {
        phrases.forEach((normalized, phrase) -> jdbc.sql(
                "insert into filter_rule (profile_id,rule_type,phrase,normalized) values (1,:type,:phrase,:norm)")
            .param("type", type).param("phrase", phrase).param("norm", normalized).update());
    }
}
