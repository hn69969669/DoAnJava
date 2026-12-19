package vn.goctin.source;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.goctin.reader.ReaderProfile;
import vn.goctin.reader.ReaderProfileRepository;
import java.util.List;
import java.util.Set;

@Service
public class Subscriptions {
    private final SubscriptionRepository repository;
    private final CatalogService catalog;
    private final ReaderProfileRepository profiles;
    private final TransactionTemplate tx;

    public Subscriptions(SubscriptionRepository repository, CatalogService catalog,
                         ReaderProfileRepository profiles, TransactionTemplate tx) {
        this.repository = repository;
        this.catalog = catalog;
        this.profiles = profiles;
        this.tx = tx;
    }

    public synchronized void set(long sourceId, boolean following) {
        tx.executeWithoutResult(status -> {
            profiles.lockLocal();
            var source = catalog.target(sourceId);
            var current = repository.findByProfileIdAndSourceId(ReaderProfile.LOCAL_ID, sourceId);
            if (following && current.isEmpty()) {
                repository.save(new Subscription(profiles.localReference(), source));
            }
            if (!following) current.ifPresent(repository::delete);
        });
    }

    public Set<Long> followed() { return Set.copyOf(repository.sourceIds(ReaderProfile.LOCAL_ID)); }

    public List<SourceTarget> followedTargets() {
        var ids = followed();
        return catalog.targets().stream().filter(target -> ids.contains(target.getId())).toList();
    }
}
