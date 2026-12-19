package vn.goctin.session;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.InvalidInputException;
import vn.goctin.ResourceNotFoundException;
import vn.goctin.reader.*;
import java.time.*;
import java.util.*;

@Service
public class ReadingSessions {
    private final SessionRepository repository;
    private final ReaderProfileRepository profiles;
    private final ReaderFeed feed;
    private final ItemStates states;
    ReadingSessions(SessionRepository repository, ReaderProfileRepository profiles, ReaderFeed feed, ItemStates states) {
        this.repository = repository;
        this.profiles = profiles;
        this.feed = feed;
        this.states = states;
    }

    public record Entry(int position, long itemId, String title, String url, boolean available, String action, String excerpt) {}
    public record View(long id, String status, List<Entry> entries) {
        public long getDone() { return entries.stream().filter(e -> e.action != null).count(); }
        public Entry getCurrent() {
            return "OPEN".equals(status) ? entries.stream().filter(e -> e.action == null).findFirst().orElse(null) : null;
        }
    }

    public Optional<Long> active() {
        return repository.active();
    }

    @Transactional
    public Optional<Long> start(int size) {
        return start(size, null);
    }

    @Transactional
    public Optional<Long> start(ReaderFeed.Criteria criteria) {
        return start(criteria.size(), criteria);
    }

    private Optional<Long> start(int size, ReaderFeed.Criteria criteria) {
        if (size < 1 || size > 20) throw new InvalidInputException();
        profiles.lockLocal();
        var existing = active();
        if (existing.isPresent()) return existing;
        var ids = criteria == null ? feed.sessionCandidates(size) : feed.sessionCandidates(criteria);
        if (ids.isEmpty()) return Optional.empty();
        return Optional.of(repository.create(ids, now()));
    }

    public View get(long id) {
        var status = repository.status(id).orElseThrow(ResourceNotFoundException::new);
        var entries = repository.entries(id);
        return new View(id,status,entries);
    }

    @Transactional
    public void act(long id, int position, String action) {
        if (!Set.of("READ","SAVED","SKIPPED").contains(action)) throw new InvalidInputException();
        profiles.lockLocal();
        var view = get(id);
        var current = view.getCurrent();
        // A retried or stale form must never process the next article.
        if (current == null || current.position != position) return;
        if (!current.available) action = "UNAVAILABLE";
        if ("READ".equals(action)) states.set(current.itemId,"read",true);
        if ("SAVED".equals(action)) states.set(current.itemId,"saved",true);
        repository.mark(id, position, action, now());
        if (view.getDone()+1 == view.entries.size()) close(id,"COMPLETED");
    }

    @Transactional
    public void end(long id) {
        profiles.lockLocal();
        get(id);
        close(id,"ENDED");
    }

    private void close(long id,String reason) {
        repository.close(id, reason, now());
    }
    private OffsetDateTime now() { return OffsetDateTime.now(ZoneOffset.UTC); }
}
