package vn.goctin.source;

import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@EnableScheduling
@Profile("!demo & !test")
@ConditionalOnProperty(name="app.sync.scheduled-enabled", havingValue="true")
class ScheduledRss {
    private final FeedSync sync;
    private final RssRefreshSettings settings;
    private RssRefreshSettings.Schedule seen;
    private long lastStart;

    ScheduledRss(FeedSync sync, RssRefreshSettings settings) {
        this.sync = sync;
        this.settings = settings;
    }

    // Only check the deadline here; RSS I/O is handled by FeedSync's single worker.
    @Scheduled(initialDelayString = "${app.sync.check-ms:15000}", fixedDelayString = "${app.sync.check-ms:15000}")
    public void update() {
        var schedule = settings.schedule();
        if (schedule != seen) {
            seen = schedule;
            lastStart = seen.changedAt();
        }
        if (seen.intervalMs() == 0 || sync.status().running()) return;
        long now = System.nanoTime();
        if (now - lastStart >= TimeUnit.MILLISECONDS.toNanos(seen.intervalMs())) {
            lastStart = now;
            sync.start(null);
        }
    }
}
