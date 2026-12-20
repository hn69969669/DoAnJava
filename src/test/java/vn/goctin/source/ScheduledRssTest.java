package vn.goctin.source;

import vn.goctin.InvalidInputException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScheduledRssTest {
    @TempDir Path temp;
    @Test void enabledLiveProfileInvokesTheSameSyncServiceWithoutNetwork() throws InterruptedException {
        var tick = new CountDownLatch(1);
        try (var context = start("default", true, tick)) {
            assertThat(context.getBeansOfType(ScheduledRss.class)).hasSize(1);
            assertThat(tick.await(4, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test void disabledLiveAndEnabledDemoOrTestDoNotRegisterRssSchedule() {
        try (var live = start("default", false, new CountDownLatch(1));
             var demo = start("demo", true, new CountDownLatch(1));
             var test = start("test", true, new CountDownLatch(1))) {
            assertThat(live.getBeansOfType(ScheduledRss.class)).isEmpty();
            assertThat(demo.getBeansOfType(ScheduledRss.class)).isEmpty();
            assertThat(test.getBeansOfType(ScheduledRss.class)).isEmpty();
        }
    }

    @Test void storesValidPreferencesAndHonorsDeploymentOptOut() throws Exception {
        var file = temp.resolve("library-a").resolve("rss-refresh-minutes.txt");
        var settings = new RssRefreshSettings(true, file, 1_800_000);
        assertThat(settings.selectedMinutes()).isEqualTo(30);
        var initial = settings.schedule();
        settings.select(15);
        assertThat(settings.schedule()).isNotSameAs(initial);
        assertThat(settings.label()).isEqualTo("15 phút");
        assertThat(new RssRefreshSettings(true, file, 1_800_000).selectedMinutes()).isEqualTo(15);
        assertThatThrownBy(() -> settings.select(1)).isInstanceOf(InvalidInputException.class);
        assertThat(Files.readString(file)).isEqualTo("15");
        var disabled = new RssRefreshSettings(false, file, 1_800_000);
        assertThat(disabled.schedule().intervalMs()).isZero();
        assertThatThrownBy(() -> disabled.select(30)).isInstanceOf(InvalidInputException.class);
        assertThat(Files.readString(file)).isEqualTo("15");
        settings.select(0);
        assertThat(new RssRefreshSettings(true, file, 1_800_000).selectedMinutes()).isZero();
        Files.writeString(file, "Invalid");
        assertThat(new RssRefreshSettings(true, file, 1_800_000).selectedMinutes()).isEqualTo(30);
        var otherLibrary = temp.resolve("library-b").resolve("rss-refresh-minutes.txt");
        assertThat(new RssRefreshSettings(true, otherLibrary, 1_800_000).selectedMinutes()).isEqualTo(30);
    }

    private AnnotationConfigApplicationContext start(String profile, boolean enabled, CountDownLatch tick) {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles(profile);
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("schedule-fixture",
            Map.of("app.sync.scheduled-enabled", Boolean.toString(enabled), "app.sync.check-ms", "20")));
        context.registerBean(FeedSync.class, () -> new FeedSync(null,null,null,null) {
            @Override public String start(Long id) {
                if (id == null) tick.countDown();
                return "stub";
            }
        });
        context.registerBean(RssRefreshSettings.class, () ->
            new RssRefreshSettings(enabled && profile.equals("default"), temp.resolve(profile + ".txt"), 50));
        context.register(ScheduledRss.class);
        context.refresh();
        return context;
    }
}
