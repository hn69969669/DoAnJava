package vn.goctin.source;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import java.io.IOException;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

@Service
public class FeedSync {
    private static final Logger log = LoggerFactory.getLogger(FeedSync.class);
    // One importer at a time, including across feeds that share a canonical article.
    public record Status(boolean running, String message) {}
    private static final String BUSY = "Đang có lượt đồng bộ. Hãy thử lại sau.";
    private volatile Status status = new Status(false, "");
    private final ExecutorService worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("rss-sync").factory());
    private final CatalogService catalog;
    private final Subscriptions subscriptions;
    private final RssReader reader;
    private final FeedImport importer;

    FeedSync(CatalogService catalog, Subscriptions subscriptions, RssReader reader, FeedImport importer) {
        this.catalog = catalog;
        this.subscriptions = subscriptions;
        this.reader = reader;
        this.importer = importer;
    }

    public Status status() { return status; }

    // Reserve before submitting so double clicks and scheduled ticks cannot queue another import.
    private synchronized boolean reserve(Long filter) {
        if (filter != null) catalog.target(filter);
        if (status.running()) return false;
        status = new Status(true, "Đang chuẩn bị đồng bộ RSS…");
        return true;
    }

    public String start(Long filter) {
        return submit(filter, false);
    }

    public String startAll() {
        return submit(null, true);
    }

    private String submit(Long filter, boolean followAll) {
        if (!reserve(filter)) return BUSY;
        try {
            worker.execute(() -> runReserved(filter, followAll));
            return "";
        } catch (RejectedExecutionException e) {
            status = new Status(false, "Không thể bắt đầu đồng bộ khi ứng dụng đang đóng.");
            return status.message();
        }
    }

    public String sync(Long filter) {
        return reserve(filter) ? runReserved(filter, false) : BUSY;
    }

    public String followAllAndSync() {
        return reserve(null) ? runReserved(null, true) : BUSY;
    }

    private String runReserved(Long filter, boolean followAll) {
        String result = "Đồng bộ bị gián đoạn. Hãy thử lại.";
        try {
            if (followAll) {
                for (var target : catalog.starterTargets()) subscriptions.set(target.getId(), true);
            }
            result = importFeeds(filter);
            return result;
        } catch (RuntimeException e) {
            log.error("Không hoàn tất lượt đồng bộ RSS", e);
            return result;
        } finally {
            status = new Status(false, result);
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }

    private String importFeeds(Long filter) {
        var following = subscriptions.followed();
        var targets = catalog.targets().stream()
            .filter(s -> following.contains(s.getId()) && (filter == null || filter.equals(s.getId())))
            .toList();
        if (targets.isEmpty()) return "Chưa chọn nguồn theo dõi để đồng bộ.";
        int ok = 0;
        int errors = 0;
        int unfollowed = 0;
        for (var source : targets) {
            status = new Status(true, "Đang cập nhật %d/%d · %s · %s".formatted(
                ok + errors + unfollowed + 1, targets.size(), source.getPublisher(), source.getLabel()));
            long id = source.getId();
            try {
                // The user may have unfollowed a queued source while the previous one was loading.
                if (!subscriptions.followed().contains(id)) {
                    unfollowed++;
                    continue;
                }
                importer.attempt(id);
                var batch = reader.fetch(catalog.entry(source));
                if (importer.persist(id, batch)) ok++;
                else errors++;
            } catch (IOException e) {
                log.warn("RSS {}: {}", source.getCatalogKey(), e.getMessage());
                recordFailure(id, e.getMessage());
                errors++;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                recordFailure(id, "Đồng bộ bị ngắt.");
                return "Đồng bộ bị ngắt. Dữ liệu đã lưu vẫn được giữ.";
            } catch (RuntimeException e) {
                log.error("Lỗi ghi RSS {}", source.getCatalogKey(), e);
                recordFailure(id, "Không lưu được nguồn. Dữ liệu cũ được giữ.");
                errors++;
            }
        }
        var summary = "Đã đồng bộ %d nguồn, %d nguồn lỗi.".formatted(ok, errors);
        return unfollowed == 0 ? summary : summary + " Bỏ qua %d nguồn đã bỏ theo dõi.".formatted(unfollowed);
    }

    private void recordFailure(long id, String message) {
        try {
            importer.fail(id, message);
        } catch (RuntimeException statusError) {
            log.error("Không lưu được trạng thái nguồn {}", id, statusError);
        }
    }
}
