package goctin.video;

import java.time.Instant;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import goctin.video.youtube.YouTubeClient;
import goctin.video.youtube.YouTubeOAuth;

@Service
class SubscriptionVideoFeed {
    record Clip(String id, String title, String publisher, String channel, Instant published, String duration) {}
    record Result(List<Clip> clips, int channels, boolean loading, String message) {}
    private record Cached(Instant fetched, List<Clip> clips) {}
    private final YouTubeOAuth oauth;
    private final YouTubeClient client;
    private final Map<String, Cached> cache = new LinkedHashMap<>();
    private volatile Result current;
    private Instant retry = Instant.EPOCH;

    SubscriptionVideoFeed(YouTubeOAuth oauth, YouTubeClient client) {
        this.oauth = oauth;
        this.client = client;
        current = new Result(List.of(), 0, oauth.configured(), "");
    }

    boolean enabled() { return oauth.configured(); }
    Result list() { return current; }

    private void publish(int channels, boolean loading, String message) {
        var clips = cache.values().stream().flatMap(c -> c.clips().stream()).toList();
        current = new Result(clips, channels, loading, message);
    }

    @Scheduled(initialDelay = 1000, fixedDelay = 900000)
    synchronized void refresh() {
        if (!enabled()) return;
        var now = Instant.now();
        cache.values().removeIf(c -> c.fetched().isBefore(now.minusSeconds(86400)));
        if (now.isBefore(retry)) {
            publish(current.channels(), false, current.message());
            return;
        }
        try {
            var access = oauth.accessToken();
            var ids = oauth.subscriptions(access);
            cache.keySet().retainAll(ids);
            var due = ids.stream().filter(id -> !cache.containsKey(id)
                    || cache.get(id).fetched().isBefore(now.minusSeconds(3600)))
                .sorted(Comparator.comparing(id -> cache.containsKey(id) ? cache.get(id).fetched() : Instant.EPOCH))
                .limit(10).toList();
            int errors = 0;
            for (var id : due) {
                try {
                    var snapshot = client.fetchSubscribed(id, List.of(), access);
                    var clips = snapshot.videos().stream().map(video -> new Clip(video.id(), video.title(),
                        snapshot.channelTitle(), id, video.publishedAt(), video.duration())).toList();
                    cache.put(id, new Cached(now, clips));
                    publish(ids.size(), true, "");
                } catch (YouTubeClient.Failure e) {
                    errors++;
                    if (e.kind() == YouTubeClient.Kind.RATE_LIMITED || e.kind() == YouTubeClient.Kind.AUTH
                            || e.retryAfterSeconds() != null) {
                        backoff(e.retryAfterSeconds());
                        break;
                    }
                }
            }
            publish(ids.size(), false, errors > 0 ? "Một số kênh chưa cập nhật được. Góc Tin sẽ thử lại."
                : ids.isEmpty() ? "Tài khoản này chưa có kênh đăng ký." : "");
        } catch (YouTubeOAuth.Failure e) {
            if (e.revoked()) cache.clear();
            backoff(e.retryAfter());
            publish(e.revoked() ? 0 : current.channels(), false, e.getMessage());
        }
    }

    private void backoff(Long seconds) {
        retry = Instant.now().plusSeconds(seconds == null ? 900 : Math.clamp(seconds, 900L, 86400L));
    }
}
