package vn.goctin.translation;

import vn.goctin.content.ContentItem;
import vn.goctin.source.CatalogService;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
class ArticleTranslations {
    static final int DAILY_LIMIT = 60;
    private static final int CACHE_LIMIT = 256;
    private static final int MAX_ACTIVE = 3;
    private final TranslationSettings.Connection connection;
    private final TranslationClient client;
    private final Clock utc;
    private final Map<Input, Result> cache = new LinkedHashMap<>(16, .75f, true);
    private final Set<Input> active = new HashSet<>();
    private LocalDate date;
    private int attempts;

    @Autowired
    ArticleTranslations(TranslationSettings settings, CatalogService catalog, TranslationClient client) {
        this(settings.connection(catalog.isDemo()), client, Clock.systemUTC());
    }

    ArticleTranslations(TranslationSettings.Connection connection, TranslationClient client, Clock utc) {
        this.connection = connection;
        this.client = client;
        this.utc = utc;
    }

    record Result(String title, String summary) {}
    private record Input(String title, String summary) {}

    enum Problem {
        DISABLED("Dịch tiếng Việt chưa được cấu hình. Bạn vẫn có thể đọc bản gốc."),
        PROVIDER("Chưa thể dịch lúc này. Bạn vẫn có thể đọc bản gốc."),
        LIMIT("Đã chạm giới hạn dịch của ứng dụng. Bạn vẫn có thể đọc bản gốc."),
        BUSY("Đang có yêu cầu dịch khác. Vui lòng thử lại sau.");
        final String message;
        Problem(String message) { this.message = message; }
    }

    static final class Unavailable extends RuntimeException {
        final Problem problem;
        Unavailable(Problem problem) { super(problem.message); this.problem = problem; }
    }

    Result translate(ContentItem article) {
        if (connection == null) throw new Unavailable(Problem.DISABLED);
        Input input = new Input(limit(article.getTitle(), 300), limit(article.getExcerpt(), 2000));
        if (input.title().isBlank()) throw new Unavailable(Problem.PROVIDER);
        synchronized (this) {
            Result saved = cache.get(input);
            if (saved != null) return saved;

            LocalDate today = LocalDate.now(utc);
            if (!today.equals(date)) { date = today; attempts = 0; }
            if (attempts >= DAILY_LIMIT) throw new Unavailable(Problem.LIMIT);
            if (active.size() >= MAX_ACTIVE || !active.add(input)) throw new Unavailable(Problem.BUSY);
            attempts++;
        }

        try {
            var inputFields = input.summary().isBlank() ? List.of(input.title()) : List.of(input.title(), input.summary());
            List<String> translated = client.translate(connection, inputFields);
            Result result = new Result(translated.get(0), translated.size() == 2 ? translated.get(1) : "");
            synchronized (this) {
                cache.put(input, result);
                if (cache.size() > CACHE_LIMIT) cache.remove(cache.keySet().iterator().next());
            }
            return result;
        } catch (IOException | RuntimeException ex) {
            // Provider messages, credentials and upstream URLs never go to the browser or logs.
            throw new Unavailable(Problem.PROVIDER);
        } finally {
            synchronized (this) { active.remove(input); }
        }
    }

    private static String limit(String value, int maxCodePoints) {
        if (value == null) return "";
        String clean = value.strip();
        return clean.codePointCount(0, clean.length()) <= maxCodePoints ? clean
            : clean.substring(0, clean.offsetByCodePoints(0, maxCodePoints));
    }
}
