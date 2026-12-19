package vn.goctin.video;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.reader.ReaderProfileRepository;
import vn.goctin.video.youtube.YouTubeClient;

@Service
class VideoWriter {
    static final int RETENTION_DAYS = 29;

    private final VideoRepository repository;
    private final ReaderProfileRepository profiles;

    VideoWriter(VideoRepository repository, ReaderProfileRepository profiles) {
        this.repository = repository;
        this.profiles = profiles;
    }

    @Transactional
    public boolean begin(String channel, boolean demo) {
        profiles.lockLocal();
        var channels = repository.channels();
        var existing = channels.stream().filter(c -> c.id().equals(channel)).findFirst();
        var timestamp = now();
        if (!demo && existing.map(VideoRepository.Channel::nextAttempt)
                .filter(next -> next.isAfter(timestamp)).isPresent()) return false;
        if (existing.isEmpty() && channels.size() >= 5) return false;
        repository.recordAttempt(channel, timestamp, demo ? null : timestamp.plusMinutes(5));
        return true;
    }

    @Transactional
    public void failure(String channel, String status, Long retry) {
        profiles.lockLocal();
        // Respect provider backoff without leaking request or credential details.
        long delay = retry == null ? 300 : Math.max(300, retry);
        repository.recordFailure(channel, shorten(status, 300),
            now().plusSeconds(Math.min(delay, Duration.ofDays(365).toSeconds())));
    }

    @Transactional
    public void apply(YouTubeClient.Snapshot snapshot, boolean demo) {
        profiles.lockLocal();
        for (String id : snapshot.unavailableIds()) {
            repository.itemId(snapshot.channelId(), id).ifPresent(repository::remove);
        }
        var timestamp = now();
        var publisher = shorten(snapshot.channelTitle(), 150);
        for (var video : snapshot.videos()) {
            var published = video.publishedAt() == null ? null : video.publishedAt().atOffset(ZoneOffset.UTC);
            repository.upsert(snapshot.channelId(), video.id(), publisher, shorten(video.title(), 600),
                shorten(video.excerpt(), 1500), video.url(), published, shorten(video.duration(), 40), timestamp);
        }
        repository.recordSuccess(snapshot.channelId(),
            (demo ? "Dữ liệu mô phỏng: " : "Đã đồng bộ: ") + snapshot.videos().size() + " video.");
    }

    @Transactional
    public void purge() {
        profiles.lockLocal();
        repository.expiredIds(now().minusDays(RETENTION_DAYS)).forEach(repository::remove);
    }

    @Transactional
    public void removeChannel(String id) {
        profiles.lockLocal();
        repository.channelItemIds(id).forEach(repository::remove);
        repository.deleteChannel(id);
    }

    static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    private String shorten(String value, int max) {
        if (value == null || value.length() <= max) return value;
        return value.substring(0, Character.isHighSurrogate(value.charAt(max-1)) ? max-1 : max);
    }
}
