package vn.goctin.source;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.goctin.ResourceNotFoundException;
import java.util.*;

@Service
public class CatalogService implements SmartInitializingSingleton {
    private final SourceRepository sources;
    private final FeedCatalog catalog;
    private final boolean demo;
    private final TransactionTemplate transactions;

    public CatalogService(SourceRepository sources, FeedCatalog catalog, Environment environment, TransactionTemplate transactions) {
        this.sources = sources;
        this.catalog = catalog;
        this.transactions = transactions;
        demo = environment.acceptsProfiles(Profiles.of("demo"));
        if (catalog.rss().stream().anyMatch(e -> (e.fixture() != null) != demo)) {
            throw new IllegalStateException("Profile và loại nguồn RSS không khớp.");
        }
    }

    @Override
    public void afterSingletonsInstantiated() {
        // Commit the catalog before the web server accepts the first request.
        transactions.executeWithoutResult(status -> {
            for (var entry : catalog.rss()) {
                var target = sources.findByCatalogKey(entry.key()).orElseGet(() -> new SourceTarget(entry.key()));
                target.configure(entry);
                sources.save(target);
            }
        });
    }

    public boolean isDemo() { return demo; }
    public Set<String> rssKeys() {
        return Set.copyOf(catalog.rss().stream().map(FeedCatalog.Entry::key).toList());
    }
    public List<SourceTarget> targets() {
        return catalog.rss().stream().map(e -> sources.findByCatalogKey(e.key()).orElseThrow()).toList();
    }
    List<SourceTarget> starterTargets() {
        return targets().stream().filter(source -> "vi".equals(entry(source).language())).toList();
    }
    public SourceTarget target(long id) {
        var source = sources.findById(id).orElseThrow(ResourceNotFoundException::new);
        entry(source);
        return source;
    }
    FeedCatalog.Entry entry(SourceTarget source) {
        return catalog.rss().stream().filter(e -> e.key().equals(source.getCatalogKey()))
            .findFirst().orElseThrow(ResourceNotFoundException::new);
    }
}
