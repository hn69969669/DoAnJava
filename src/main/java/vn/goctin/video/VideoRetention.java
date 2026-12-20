package vn.goctin.video;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.*;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

@Configuration
@EnableScheduling
@Profile("m4 & !demo & !test")
class VideoRetention {
    private final VideoService videos;
    VideoRetention(VideoService videos) { this.videos=videos; }
    @EventListener(ApplicationReadyEvent.class)
    public void start() { videos.purge(); }
    @Scheduled(initialDelay=3600000,fixedDelay=3600000)
    public void clean() { videos.purge(); }
}
