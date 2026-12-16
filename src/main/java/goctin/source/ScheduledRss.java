package goctin.source;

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
    ScheduledRss(FeedSync sync) { this.sync = sync; }

    @Scheduled(initialDelayString = "${app.sync.interval-ms:1800000}", fixedDelayString = "${app.sync.interval-ms:1800000}")
    public void update() { sync.sync(null); }
}
