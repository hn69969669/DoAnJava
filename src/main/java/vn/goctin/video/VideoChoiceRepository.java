package vn.goctin.video;

import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class VideoChoiceRepository {
    private final JdbcClient jdbc;

    VideoChoiceRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    record Flags(boolean later, boolean hidden) {}

    Map<String, Flags> choices(String owner) {
        var result = new HashMap<String, Flags>();
        jdbc.sql("""
            select video_id,watch_later,hidden from subscription_video_choice
            where profile_id=1 and owner_channel=:owner
            """).param("owner", owner).query((rs,n) -> Map.entry(rs.getString(1),
                new Flags(rs.getBoolean(2), rs.getBoolean(3)))).list()
            .forEach(row -> result.put(row.getKey(), row.getValue()));
        return result;
    }

    void save(String owner, String id, Flags flags) {
        jdbc.sql("""
            merge into subscription_video_choice(profile_id,owner_channel,video_id,watch_later,hidden)
            key(profile_id,owner_channel,video_id) values(1,:owner,:id,:later,:hidden)
            """).param("owner", owner).param("id", id).param("later", flags.later())
            .param("hidden", flags.hidden()).update();
    }
}
