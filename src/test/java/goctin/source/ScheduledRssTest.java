package goctin.source;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ScheduledRssTest {
    @Test void enabledLiveProfileInvokesTheSameSyncServiceWithoutNetwork() throws InterruptedException {
        var tick = new CountDownLatch(1);
        try (var context = start("default", true, tick)) {
            assertThat(context.getBeansOfType(ScheduledRss.class)).hasSize(1);
            assertThat(tick.await(4, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test void disabledLiveAndEnabledDemoDoNotRegisterRssSchedule() {
        try (var live = start("default", false, new CountDownLatch(1));
             var demo = start("demo", true, new CountDownLatch(1))) {
            assertThat(live.getBeansOfType(ScheduledRss.class)).isEmpty();
            assertThat(demo.getBeansOfType(ScheduledRss.class)).isEmpty();
        }
    }

    private AnnotationConfigApplicationContext start(String profile, boolean enabled, CountDownLatch tick) {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles(profile);
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("schedule-fixture",
            Map.of("app.sync.scheduled-enabled", Boolean.toString(enabled), "app.sync.interval-ms", "50")));
        context.registerBean(FeedSync.class, () -> new FeedSync(null,null,null,null) {
            @Override public String sync(Long id) {
                if (id == null) tick.countDown();
                return "stub";
            }
        });
        context.register(ScheduledRss.class);
        context.refresh();
        return context;
    }
}
