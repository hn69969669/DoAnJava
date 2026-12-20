package vn.goctin.video;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;

@Repository
public class VideoRepository {
    private final JdbcClient jdbc;
    VideoRepository(JdbcClient jdbc) { this.jdbc=jdbc; }

    record Channel(String id, String status, OffsetDateTime nextAttempt) {}
    public record Video(long id, String videoId, String title, String publisher, String excerpt, String url, String duration) {
        public String durationLabel() { return VideoRepository.durationLabel(duration); }
    }

    static String durationLabel(String duration) {
        if (duration == null) return "";
        try {
            var time = Duration.parse(duration);
            return time.toHours() > 0
                ? String.format(Locale.ROOT, "%d:%02d:%02d", time.toHours(), time.toMinutesPart(), time.toSecondsPart())
                : String.format(Locale.ROOT, "%d:%02d", time.toMinutesPart(), time.toSecondsPart());
        } catch (java.time.format.DateTimeParseException e) {
            return duration;
        }
    }

    List<Channel> channels() {
        return jdbc.sql("select channel_id,status,next_attempt from youtube_channel order by channel_id")
            .query((rs,n) -> new Channel(rs.getString(1),rs.getString(2),rs.getObject(3,OffsetDateTime.class))).list();
    }

    List<String> videoIds(String channel) {
        return jdbc.sql("select video_id from youtube_metadata where channel_id=:id order by video_id")
            .param("id",channel).query(String.class).list();
    }

    private static final String VISIBLE = """
        from youtube_metadata m join content_item c on m.item_id=c.id
        where m.verified_at>:cutoff and c.available=true
        """;

    long visibleCount(OffsetDateTime cutoff) {
        return jdbc.sql("select count(*) " + VISIBLE).param("cutoff", cutoff).query(Long.class).single();
    }

    private static final String ORDER = " order by c.feed_time desc,c.id desc";
    private static final String VIDEO_COLUMNS = """
        select c.id,m.video_id,c.title,c.publisher,c.excerpt,c.original_url,m.duration
        """ + VISIBLE;
    private static final RowMapper<Video> VIDEO = (rs, n) -> new Video(rs.getLong(1), rs.getString(2),
        rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7));

    List<Video> videos(OffsetDateTime cutoff, int size, long offset) {
        return jdbc.sql(VIDEO_COLUMNS + ORDER + " limit :size offset :offset")
            .param("cutoff", cutoff).param("size", size).param("offset", offset).query(VIDEO).list();
    }

    record Candidate(long id, String title, String publisher) {}

    Stream<Candidate> candidates(OffsetDateTime cutoff) {
        return jdbc.sql("select c.id,c.title,c.publisher " + VISIBLE + ORDER).param("cutoff", cutoff)
            .query((rs, n) -> new Candidate(rs.getLong(1), rs.getString(2), rs.getString(3))).stream();
    }

    List<Video> videos(OffsetDateTime cutoff, List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        return jdbc.sql(VIDEO_COLUMNS + " and c.id in (:ids)" + ORDER)
            .param("cutoff", cutoff).param("ids", ids).query(VIDEO).list();
    }

    void recordAttempt(String channel, OffsetDateTime timestamp, OffsetDateTime next) {
        jdbc.sql("merge into youtube_channel(channel_id,last_attempt,next_attempt,status) key(channel_id) values(:id,:now,:next,:status)")
            .param("id",channel).param("now",timestamp).param("next",next,java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
            .param("status","Đã bắt đầu kiểm tra.").update();
    }

    void recordFailure(String channel, String status, OffsetDateTime next) {
        jdbc.sql("update youtube_channel set status=:status,next_attempt=:next where channel_id=:id")
            .param("status",status).param("id",channel).param("next",next).update();
    }

    Optional<Long> itemId(String channel, String videoId) {
        return jdbc.sql("select item_id from youtube_metadata where channel_id=:channel and video_id=:video")
            .param("channel", channel).param("video", videoId).query(Long.class).optional();
    }

    void upsert(String channelId, String videoId, String publisher, String title, String excerpt,
                String url, OffsetDateTime published, String duration, OffsetDateTime timestamp) {
        var existing=jdbc.sql("select item_id from youtube_metadata where video_id=:id").param("id",videoId).query(Long.class).optional();
        long itemId;
        if (existing.isEmpty()) {
            var key=new GeneratedKeyHolder();
            jdbc.sql("""
                insert into content_item(platform,item_type,identity_key,native_id,publisher,title,excerpt,original_url,published_at,first_seen,updated_at,available)
                values('YOUTUBE','VIDEO',:key,:native,:publisher,:title,:excerpt,:url,:published,:now,:now,true)
                """).param("key","YOUTUBE:"+videoId).param("native",videoId).param("publisher",publisher).param("title",title)
                .param("excerpt",excerpt).param("url",url).param("published",published,java.sql.Types.TIMESTAMP_WITH_TIMEZONE).param("now",timestamp).update(key,"id");
            itemId=Objects.requireNonNull(key.getKey()).longValue();
        } else {
            itemId=existing.get();
            jdbc.sql("update content_item set publisher=:publisher,title=:title,excerpt=:excerpt,published_at=coalesce(:published,published_at),updated_at=:now,available=true where id=:id")
                .param("id",itemId).param("publisher",publisher).param("title",title).param("excerpt",excerpt)
                .param("published",published,java.sql.Types.TIMESTAMP_WITH_TIMEZONE).param("now",timestamp).update();
        }
        jdbc.sql("merge into youtube_metadata(item_id,channel_id,video_id,duration,verified_at) key(item_id) values(:id,:channel,:video,:duration,:now)")
            .param("id",itemId).param("channel",channelId).param("video",videoId)
            .param("duration",duration).param("now",timestamp).update();
    }

    void recordSuccess(String channel, String status) {
        jdbc.sql("update youtube_channel set status=:status where channel_id=:id")
            .param("id", channel).param("status", status).update();
    }

    List<Long> expiredIds(OffsetDateTime cutoff) {
        return jdbc.sql("select item_id from youtube_metadata where verified_at<=:cutoff")
            .param("cutoff", cutoff).query(Long.class).list();
    }

    List<Long> channelItemIds(String id) {
        return jdbc.sql("select item_id from youtube_metadata where channel_id=:id")
            .param("id", id).query(Long.class).list();
    }

    void deleteChannel(String id) {
        jdbc.sql("delete from youtube_channel where channel_id=:id").param("id", id).update();
    }

    void remove(long id) {
        jdbc.sql("delete from user_item_state where item_id=:id").param("id",id).update();
        jdbc.sql("delete from content_item where id=:id and platform='YOUTUBE'").param("id",id).update();
    }
}
