package goctin.reader;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import goctin.content.ContentItem;
import goctin.InvalidInputException;

@Service
public class ReaderRules {
    static final int MAX_LIST_LENGTH = 8_000;
    private static final int MAX_PHRASE_LENGTH = 120;
    private final ReaderRuleRepository repository;
    private final ReaderProfileRepository profiles;

    ReaderRules(ReaderRuleRepository repository, ReaderProfileRepository profiles) {
        this.repository = repository;
        this.profiles = profiles;
    }

    public record Rule(String type, String phrase, Pattern pattern) {}
    public record Decision(boolean show, String reason) {}

    public List<Rule> rules() {
        return repository.findAll().stream()
            .map(phrase -> new Rule(phrase.type(), phrase.text(), boundary(phrase.normalized())))
            .toList();
    }
    public String text(List<Rule> rules, String type) {
        return rules.stream().filter(rule -> rule.type().equals(type)).map(Rule::phrase).collect(Collectors.joining("\n"));
    }

    @Transactional
    public void replace(String include, String exclude) {
        var good = parse(include);
        var bad = parse(exclude);
        profiles.lockLocal();
        repository.clear();
        repository.insert("INCLUDE", good);
        repository.insert("EXCLUDE", bad);
    }

    @Transactional
    public boolean remove(String type, String phrase) {
        if ((!"INCLUDE".equals(type) && !"EXCLUDE".equals(type)) || phrase == null
                || phrase.isBlank() || phrase.length() > MAX_PHRASE_LENGTH) throw new InvalidInputException();
        var normalized = normal(phrase.strip());
        if (normalized.length() > MAX_PHRASE_LENGTH) throw new InvalidInputException();
        profiles.lockLocal();
        return repository.remove(type, normalized);
    }

    private LinkedHashMap<String,String> parse(String input) {
        if (input.length() > MAX_LIST_LENGTH) throw invalid();
        var phrases = new LinkedHashMap<String,String>();
        input.lines().map(String::strip).filter(s -> !s.isEmpty()).forEach(s -> {
            var normalized = normal(s);
            if (normalized.length() > MAX_PHRASE_LENGTH || s.length() > MAX_PHRASE_LENGTH) throw invalid();
            phrases.putIfAbsent(normalized, s);
        });
        if (phrases.size() > 50) throw invalid();
        return phrases;
    }

    public static Decision decide(ContentItem article, List<Rule> rules) {
        return decide(article.getTitle(), article.getExcerpt(), rules);
    }

    static Decision decide(String rawTitle, String rawExcerpt, List<Rule> rules) {
        String title = normal(rawTitle);
        String excerpt = normal(rawExcerpt);
        boolean hasInclude = false;
        String included = null;
        for (var rule : rules) {
            String field = rule.pattern.matcher(title).find() ? "Tiêu đề"
                : rule.pattern.matcher(excerpt).find() ? "Trích đoạn" : null;
            if (rule.type.equals("EXCLUDE") && field != null) {
                return new Decision(false, field + " khớp từ loại trừ: " + rule.phrase);
            }
            if (rule.type.equals("INCLUDE")) {
                hasInclude = true;
                if (included == null && field != null) included = field + " khớp: " + rule.phrase;
            }
        }
        if (included != null) return new Decision(true, included);
        return hasInclude ? new Decision(false, "Không khớp từ khóa muốn xem")
            : new Decision(true, "Thuộc nguồn đang theo dõi");
    }

    static Pattern boundary(String word) {
        return Pattern.compile("(?<![\\p{L}\\p{N}\\p{M}_])" + Pattern.quote(word) + "(?![\\p{L}\\p{N}\\p{M}_])");
    }
    static String normal(String s) {
        return s == null ? "" : Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }
    private InvalidRules invalid() { return new InvalidRules(); }

    static class InvalidRules extends RuntimeException {
        InvalidRules() { super("Mỗi danh sách tối đa 50 cụm và 8.000 ký tự; mỗi cụm tối đa 120 ký tự."); }
    }
}
