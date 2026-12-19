package vn.goctin.reader;

import java.util.ArrayList;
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

    record Saved(ReaderRules.Scope scope, List<Phrase> phrases) {}

    Saved saved() {
        // One statement keeps the target and keywords consistent during a concurrent save.
        // Start from the profile so a scope survives when the last keyword is removed.
        return jdbc.sql("""
            select coalesce(s.scope, 'RSS') as target_scope, f.rule_type, f.phrase, f.normalized
            from reader_profile p
            left join reader_filter_scope s on s.profile_id = p.id
            left join filter_rule f on f.profile_id = p.id
            where p.id = 1 order by f.rule_type, f.normalized
            """).query(rs -> {
                if (!rs.next()) throw new IllegalStateException("Missing local reader profile");
                var scope = ReaderRules.Scope.valueOf(rs.getString("target_scope"));
                var phrases = new ArrayList<Phrase>();
                do {
                    var type = rs.getString("rule_type");
                    if (type != null) phrases.add(new Phrase(type, rs.getString("phrase"), rs.getString("normalized")));
                } while (rs.next());
                return new Saved(scope, phrases);
            });
    }

    void saveScope(ReaderRules.Scope scope) {
        jdbc.sql("merge into reader_filter_scope (profile_id, scope) key (profile_id) values (1, :scope)")
            .param("scope", scope.name()).update();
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
