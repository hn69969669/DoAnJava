package vn.goctin.reader;

import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ItemStateRepository {
    private final JdbcClient jdbc;

    ItemStateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Map<Long, ItemStates.State> findStates(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        var rows = jdbc.sql("select item_id, read_at, saved_at from user_item_state where profile_id=1 and item_id in (:ids)")
            .param("ids", ids).query((rs, i) -> Map.entry(rs.getLong(1), new ItemStates.State(rs.getObject(2) != null, rs.getObject(3) != null))).list();
        var result = new HashMap<Long, ItemStates.State>();
        rows.forEach(row -> result.put(row.getKey(), row.getValue()));
        return result;
    }

    void setTimestamp(long id, String column, OffsetDateTime timestamp) {
        jdbc.sql("merge into user_item_state (profile_id,item_id," + column + ") key (profile_id,item_id) values (1,:id,:time)")
            .param("id", id).param("time", timestamp, java.sql.Types.TIMESTAMP_WITH_TIMEZONE).update();
    }
}
