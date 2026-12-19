package vn.goctin.session;

import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class SessionRepository {
    private final JdbcClient jdbc;

    SessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Long> active() {
        return jdbc.sql("select id from reading_session where active_profile=1").query(Long.class).optional();
    }

    long create(List<Long> ids, OffsetDateTime timestamp) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("insert into reading_session(profile_id,active_profile,status,created_at) values(1,1,'OPEN',:now)")
            .param("now",timestamp).update(key, "id");
        long id = Objects.requireNonNull(key.getKey()).longValue();
        for (int i=0;i<ids.size();i++) jdbc.sql("insert into reading_session_item(session_id,position,item_id) values(:session,:pos,:item)")
            .param("session",id).param("pos",i).param("item",ids.get(i)).update();
        return id;
    }

    Optional<String> status(long id) {
        return jdbc.sql("select status from reading_session where id=:id and profile_id=1").param("id",id)
            .query(String.class).optional();
    }

    List<ReadingSessions.Entry> entries(long id) {
        return jdbc.sql("""
            select si.position, ci.id, coalesce(ci.title,'Bài không có tiêu đề'), ci.original_url, ci.available, si.action, ci.excerpt
            from reading_session_item si join content_item ci on ci.id=si.item_id
            where si.session_id=:id order by si.position
            """).param("id",id).query((rs,n) -> new ReadingSessions.Entry(rs.getInt(1),rs.getLong(2),rs.getString(3),rs.getString(4),rs.getBoolean(5),rs.getString(6),rs.getString(7))).list();
    }

    void mark(long id, int position, String action, OffsetDateTime timestamp) {
        jdbc.sql("update reading_session_item set action=:action,processed_at=:now where session_id=:id and position=:pos")
            .param("action",action).param("now",timestamp).param("id",id).param("pos",position).update();
    }

    void close(long id, String reason, OffsetDateTime timestamp) {
        jdbc.sql("update reading_session set status=:reason,finished_at=:now,active_profile=null where id=:id and active_profile=1")
            .param("reason",reason).param("now",timestamp).param("id",id).update();
    }
}
