package vn.goctin.reader;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Suggested terms only populate a draft. ReaderRules remains the saved filter. */
public final class TopicSuggestions {
    private static final int MAX_TERMS = 50;
    private static final int MAX_ID_LENGTH = 20;

    public record Topic(String id, int legacyIndex, String label, List<String> terms) {
        public String wireTerms() { return String.join("|", terms); }
    }

    record Draft(String include, String exclude, String topic, int added) {}

    private static final List<Topic> TOPICS = List.of(
        topic("programming", 0, "Lập trình", "Java", "JavaScript", "Python", "RSS", "mã nguồn mở"),
        topic("ai", 1, "Trí tuệ nhân tạo", "AI", "trí tuệ nhân tạo", "ChatGPT", "Gemini", "robot"),
        topic("devices", 2, "Thiết bị", "điện thoại", "iPhone", "Android", "laptop", "chip"),
        topic("online-safety", 3, "An toàn số", "bảo mật", "lừa đảo", "dữ liệu cá nhân", "mật khẩu"),
        topic("science", 4, "Khoa học", "vũ trụ", "môi trường", "năng lượng", "nghiên cứu"),
        topic("education", 5, "Học tập", "sinh viên", "học bổng", "tuyển sinh", "khóa học"),
        topic("gaming", 6, "Trò chơi", "game", "PUBG", "Liên Quân", "eSports"),
        topic("sports", 7, "Thể thao", "thể thao", "bóng đá", "bóng chuyền", "cầu lông"),
        topic("economy", 8, "Kinh tế", "kinh tế", "giá vàng", "thị trường", "chứng khoán"),
        topic("shopping", 9, "Mua sắm", "khuyến mãi", "giảm giá", "quảng cáo", "ưu đãi"));

    private TopicSuggestions() {}

    public static List<Topic> topics() { return TOPICS; }
    static String examples() { return "Java|trí tuệ nhân tạo|bóng đá"; }

    private static Topic topic(String id, int legacyIndex, String label, String... terms) {
        return new Topic(id, legacyIndex, label, List.of(terms));
    }

    static Draft apply(String include, String exclude, String[] ids, String destination) {
        if (ids == null || ids.length == 0 || ids.length > TOPICS.size() ||
                Arrays.stream(ids).anyMatch(id -> id == null || id.length() > MAX_ID_LENGTH) ||
                (!"include".equals(destination) && !"exclude".equals(destination))) {
            return new Draft(include, exclude, null, 0);
        }
        var requested = new LinkedHashSet<>(Arrays.asList(ids));
        var topics = TOPICS.stream().filter(topic -> requested.contains(topic.id())).toList();
        if (topics.isEmpty()) return new Draft(include, exclude, null, 0);
        boolean including = "include".equals(destination);
        var to = including ? include : exclude;
        var existing = normalized(to);
        var opposite = normalized(including ? exclude : include);
        int added = 0;
        for (var topic : topics) {
            for (var term : topic.terms()) {
                var key = ReaderRules.normal(term);
                if (existing.size() >= MAX_TERMS || existing.contains(key) || opposite.contains(key)) continue;
                var prefix = to.stripTrailing();
                var next = prefix.isEmpty() ? term : prefix + "\n" + term;
                if (next.length() > ReaderRules.MAX_LIST_LENGTH) continue;
                to = next;
                existing.add(key);
                added++;
            }
        }
        return new Draft(including ? to : include, including ? exclude : to, topics.getFirst().id(), added);
    }

    private static Set<String> normalized(String text) {
        return text.lines().map(String::strip).filter(line -> !line.isEmpty()).map(ReaderRules::normal)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
