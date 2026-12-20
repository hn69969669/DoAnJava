package vn.goctin.video;

import java.util.*;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.goctin.InvalidInputException;
import vn.goctin.reader.ReaderFeed;
import vn.goctin.reader.ReaderProfileRepository;
import vn.goctin.reader.ReaderRules;
import vn.goctin.video.SubscriptionVideoFeed.Clip;
import vn.goctin.video.SubscriptionVideoFeed.Verified;
import vn.goctin.video.VideoChoiceRepository.Flags;

@Service
public class VideoChoices {
    static class StaleConnection extends RuntimeException {}
    private static final Flags EMPTY = new Flags(false, false);
    private final SubscriptionVideoFeed feed;
    private final VideoChoiceRepository repository;
    private final ReaderProfileRepository profiles;
    private final ReaderRules rules;
    private final TransactionTemplate transaction;

    VideoChoices(SubscriptionVideoFeed feed, VideoChoiceRepository repository,
                 ReaderProfileRepository profiles, ReaderRules rules, TransactionTemplate transaction) {
        this.feed = feed;
        this.repository = repository;
        this.profiles = profiles;
        this.rules = rules;
        this.transaction = transaction;
    }

    public record Row(Clip clip, boolean later, boolean hidden, int rank) {}
    public record Page(String ticket, String account, List<Row> rows, int total,
                       SubscriptionVideoFeed.Result snapshot, String order, String channel, String query, int limit) {}
    public record Preview(String ticket, String account, List<Row> rows, int unknown, int existing) {}

    private static String label(Verified v) {
        var owner = v.owner();
        return owner.title() + " (" + owner.id() + ")";
    }

    public Page page(String order, String channel, String query, int limit, Set<String> opened) {
        if (!Set.of("for-you","new","later","hidden").contains(order) || query.length() > 120
            || channel.length() > 24 || limit < 1 || limit > 5000) throw new InvalidInputException();
        var v = feed.verified();
        if (v == null) return new Page("", "", List.of(), 0, feed.list(), order, channel, query, limit);
        var saved = repository.choices(v.owner().id());
        var selection = rules.youtubeRules();
        var term = ReaderFeed.fold(query);
        var seen = new HashSet<String>();
        var clips = v.snapshot().clips().stream()
            .filter(c -> seen.add(c.id()) && (channel.isEmpty() || channel.equals(c.channel())))
            .filter(c -> ReaderFeed.fold(c.title() + " " + c.publisher()).contains(term))
            .filter(c -> ReaderRules.decide(c.title(), c.publisher(), selection).show())
            .sorted(Comparator.comparing(Clip::published, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Clip::id)).toList();
        var counts = new HashMap<String,Integer>();
        var rows = new ArrayList<Row>();
        for (var c : clips) {
            var choice = saved.getOrDefault(c.id(), EMPTY);
            if (choice.hidden() != order.equals("hidden") || (order.equals("later") && !choice.later())) continue;
            int rank = counts.merge(c.channel(), 1, Integer::sum) - 1
                    + (opened.contains(c.id()) ? 8 : 0) - (choice.later() ? 1 : 0);
            rows.add(new Row(c, choice.later(), choice.hidden(), rank));
        }
        if (order.equals("for-you")) rows.sort(Comparator.comparingInt(Row::rank));
        return new Page(v.ticket(), label(v), rows.stream().limit(limit).toList(), rows.size(),
            v.snapshot(), order, channel, query, limit);
    }

    private <T> T update(String ticket, Function<Verified,T> action) {
        return feed.withAccount(ticket, v -> transaction.execute(status -> {
            profiles.lockLocal();
            return action.apply(v);
        }));
    }

    void change(String ticket, String video, String action) {
        update(ticket, v -> {
            if (v.snapshot().clips().stream().noneMatch(c -> c.id().equals(video))) throw new StaleConnection();
            var owner = v.owner().id();
            var flags = repository.choices(owner).getOrDefault(video, EMPTY);
            var next = switch (action) {
                case "save" -> new Flags(true, flags.hidden());
                case "remove" -> new Flags(false, flags.hidden());
                case "hide" -> new Flags(flags.later(), true);
                case "show" -> new Flags(flags.later(), false);
                default -> throw new InvalidInputException();
            };
            repository.save(owner, video, next);
            return next;
        });
    }

    private Preview match(Verified v, List<String> later, List<String> hidden) {
        if (later.size() > 500 || hidden.size() > 500) throw new InvalidInputException();
        var ids = new LinkedHashSet<>(later);
        ids.addAll(hidden);
        var available = new HashMap<String,Clip>();
        v.snapshot().clips().forEach(c -> available.put(c.id(), c));
        var existing = repository.choices(v.owner().id());
        var matched = new ArrayList<Row>();
        int unknown = 0, skipped = 0;
        for (var id : ids) {
            if (!available.containsKey(id)) unknown++;
            else if (existing.containsKey(id)) skipped++;
            else matched.add(new Row(available.get(id), later.contains(id), hidden.contains(id), 0));
        }
        return new Preview(v.ticket(), label(v), matched, unknown, skipped);
    }

    Preview preview(String ticket, List<String> later, List<String> hidden) {
        return feed.withAccount(ticket, v -> match(v, later, hidden));
    }

    Preview restore(String ticket, List<String> later, List<String> hidden) {
        return update(ticket, v -> {
            var result = match(v, later, hidden);
            for (var row : result.rows()) {
                repository.save(v.owner().id(), row.clip().id(), new Flags(row.later(), row.hidden()));
            }
            return result;
        });
    }
}
