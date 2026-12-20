package vn.goctin.video;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("m4 & !demo & !test")
@ConditionalOnProperty(name = "app.youtube.public-sync-enabled", havingValue = "true")
class ScheduledPublicVideos {
    private final VideoService videos;

    ScheduledPublicVideos(VideoService videos) {
        this.videos = videos;
    }

    @Scheduled(initialDelay = 1_800_000, fixedDelay = 1_800_000)
    public void update() {
        videos.refreshSavedChannels();
    }
}
