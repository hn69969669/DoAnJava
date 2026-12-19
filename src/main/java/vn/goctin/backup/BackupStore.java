package vn.goctin.backup;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.source.ArticlePage;

import java.net.URI;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;

@Repository
class BackupStore {
    private record Table(String name, String columns, String scope, boolean identity) {
        int width() { return columns.split(",").length; }
        String select() { return "select " + columns + " from " + name + scope + " order by 1"; }
        String insert() {
            return "insert into " + name + "(" + columns + ") values ("
                    + String.join(",", Collections.nCopies(width(), "?")) + ")";
        }
    }

    private static final String NEWS = " (select id from content_item where platform='NEWS' and item_type='ARTICLE')";
    private static final String NEWS_ITEM = " where item_id in" + NEWS;
    private static final List<Table> TABLES = List.of(
            new Table("source_target", "id,catalog_key,publisher,connector,label,locator,status,last_attempt,last_success,last_message", "", true),
            new Table("content_item", "id,platform,item_type,identity_key,native_id,publisher,author,title,excerpt,original_url,linked_url,published_at,first_seen,updated_at,available,cover_url,language", " where id in" + NEWS, true),
            new Table("item_source", "id,item_id,source_id,feed_id", NEWS_ITEM, true),
            new Table("rss_article_url", "url_key,item_id", NEWS_ITEM, false),
            new Table("subscription", "id,profile_id,source_id", "", true),
            new Table("filter_rule", "profile_id,rule_type,phrase,normalized", "", false),
            new Table("reader_filter_scope", "profile_id,scope", "", false),
            new Table("user_item_state", "profile_id,item_id,read_at,saved_at", NEWS_ITEM, false),
            new Table("reading_session", "id,profile_id,active_profile,status,created_at,finished_at", "", true),
            new Table("reading_session_item", "session_id,position,item_id,action,processed_at", "", false),
            new Table("youtube_channel", "channel_id", "", false)
    );

    private final JdbcTemplate jdbc;

    BackupStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    // The tables are read in separate queries. New rows from a concurrent RSS sync
    // must not appear halfway through a snapshot.
    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    public Map<String, List<List<String>>> snapshot() {
        Map<String, List<List<String>>> result = new LinkedHashMap<>();
        for (var table : TABLES) {
            result.put(table.name(), jdbc.query(table.select(), (row, number) -> {
                List<String> values = new ArrayList<>(table.width());
                for (int column = 1; column <= table.width(); column++) values.add(row.getString(column));
                return values;
            }));
        }
        return result;
    }

    static void validate(Map<String, List<List<String>>> data, boolean demo) {
        if (!data.keySet().equals(new HashSet<>(TABLES.stream().map(Table::name).toList()))) {
            throw new BackupFormatException("Gói chứa bảng thiếu hoặc không được hỗ trợ.");
        }
        for (var table : TABLES) {
            var rows = data.get(table.name());
            if (rows == null || rows.stream().anyMatch(row -> row == null || row.size() != table.width())) {
                throw new BackupFormatException("Cấu trúc dòng không hợp lệ trong " + table.name() + ".");
            }
            if (table.identity()) rows.forEach(row -> identity(row.getFirst()));
        }
        var scope = data.get("reader_filter_scope");
        if (scope.size() > 1 || scope.stream().anyMatch(row -> !"1".equals(row.getFirst())
                || row.getLast() == null || !Set.of("RSS", "YOUTUBE", "BOTH").contains(row.getLast()))) {
            throw new BackupFormatException("Phạm vi bộ lọc không hợp lệ.");
        }
        for (var source : data.get("source_target")) {
            String locator = source.get(5);
            if (!"RSS".equals(source.get(3)) || locator == null
                    || (demo ? !locator.startsWith("classpath:demo/rss/")
                             : !"https".equalsIgnoreCase(webUrl(locator).getScheme()))) {
                throw new BackupFormatException("Nguồn RSS không phù hợp với chế độ của bản sao.");
            }
        }
        for (var row : data.get("content_item")) {
            if (!"NEWS".equals(row.get(1)) || !"ARTICLE".equals(row.get(2))) {
                throw new BackupFormatException("Bản sao chỉ chứa nội dung RSS.");
            }
            webUrl(row.get(9));
            if (row.get(10) != null) webUrl(row.get(10));
            if (!"vi".equals(row.getLast()) && !"en".equals(row.getLast())) {
                throw new BackupFormatException("Ngôn ngữ bài RSS không hợp lệ.");
            }
            String cover = row.get(15);
            if (cover != null && !ArticlePage.allowedImageUrl(cover)) {
                throw new BackupFormatException("Đường dẫn ảnh bìa RSS không hợp lệ.");
            }
        }
        validateArticleLinks(data);
        // Do not serialize even an internal video ID if a legacy or mixed session
        // somehow refers to items outside the exported RSS collection.
        Set<String> articleIds = new HashSet<>();
        for (var article : data.get("content_item")) articleIds.add(article.getFirst());
        if (data.get("reading_session_item").stream().anyMatch(row -> !articleIds.contains(row.get(2)))) {
            throw new BackupFormatException("Vi phạm ràng buộc phiên đọc: mục không thuộc dữ liệu RSS được xuất.");
        }
        if (data.get("youtube_channel").stream().anyMatch(row ->
                row.getFirst() == null || !row.getFirst().matches("UC[A-Za-z0-9_-]{22}"))) {
            throw new BackupFormatException("Mã kênh YouTube không hợp lệ.");
        }
    }

    // Foreign keys only check child -> parent. The opposite direction matters too:
    // an article with no source disappears from the feed; losing its URL mapping
    // breaks deduplication on the next sync. Unfollowing does NOT remove item_source.
    private static void validateArticleLinks(Map<String, List<List<String>>> data) {
        var withSource = new HashSet<String>();
        for (var link : data.get("item_source")) withSource.add(link.get(1));
        var withUrl = new HashSet<String>();
        var urlOwners = new HashMap<String, String>();
        for (var alias : data.get("rss_article_url")) {
            String key = alias.get(0), owner = alias.get(1);
            if (key == null || key.isBlank() || owner == null || urlOwners.putIfAbsent(key, owner) != null) {
                throw new BackupFormatException("Khóa URL của bài RSS bị thiếu hoặc trùng.");
            }
            withUrl.add(owner);
        }
        for (var article : data.get("content_item")) {
            String id = article.getFirst(), identity = article.get(3);
            if (!withSource.contains(id)) throw new BackupFormatException("Bài RSS thiếu liên kết nguồn.");
            if (!withUrl.contains(id)) throw new BackupFormatException("Bài RSS thiếu khóa URL chống trùng.");
            if (identity == null || identity.isBlank() || !id.equals(urlOwners.get(identity))) {
                throw new BackupFormatException("Khóa nhận diện bài RSS bị thiếu hoặc trỏ sang bài khác.");
            }
        }
    }

    private static long identity(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,17}")) {
            throw new BackupFormatException("ID dữ liệu không hợp lệ.");
        }
        return Long.parseLong(value);
    }

    private static URI webUrl(String value) {
        if (value == null) throw new BackupFormatException("Bài viết thiếu đường dẫn.");
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException ex) {
            throw new BackupFormatException("Đường dẫn bài viết không hợp lệ.", ex);
        }
        if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getRawUserInfo() != null) {
            throw new BackupFormatException("Đường dẫn bài viết không hợp lệ.");
        }
        return uri;
    }

    static void importInto(Connection connection, Map<String, List<List<String>>> data) throws SQLException {
        // H2 commits DDL. Reserve future identities while the unpublished database is still empty.
        try (var statement = connection.createStatement()) {
            for (var table : TABLES) {
                if (!table.identity()) continue;
                long next = 1 + data.get(table.name()).stream().mapToLong(row -> identity(row.getFirst())).max().orElse(0);
                statement.execute("alter table " + table.name() + " alter column id restart with " + next);
            }
        }
        connection.setAutoCommit(false);
        try {
            for (var table : TABLES) {
                String sql = table.name().equals("youtube_channel")
                        ? "insert into youtube_channel(channel_id,status) values (?, 'Chờ đồng bộ lại')"
                        : table.insert();
                try (var statement = connection.prepareStatement(sql)) {
                    int pending = 0;
                    for (var row : data.get(table.name())) {
                        for (int i = 0; i < row.size(); i++) statement.setString(i + 1, row.get(i));
                        statement.addBatch();
                        if (++pending == 500) {
                            statement.executeBatch();
                            pending = 0;
                        }
                    }
                    if (pending > 0) statement.executeBatch();
                }
            }
            try (var statement = connection.createStatement();
                 var invalid = statement.executeQuery("""
                         select s.id from reading_session s left join reading_session_item i on s.id=i.session_id
                         group by s.id, s.status
                         having count(i.position) not between 1 and 20
                            or max(i.position) <> count(i.position)-1
                            or sum(case when (i.action is null) <> (i.processed_at is null) then 1 else 0 end) > 0
                            or coalesce(max(case when i.action is not null then i.position end), -1) <> count(i.action)-1
                            or (s.status='OPEN' and count(i.action)=count(i.position))
                            or (s.status='COMPLETED' and count(i.action)<>count(i.position))
                         """)) {
                if (invalid.next()) throw new SQLException("Danh sách mục phiên đọc không hợp lệ.");
            }
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        }
    }
}
