package vn.goctin.video;

import java.time.Instant;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import vn.goctin.video.youtube.YouTubeClient;
import vn.goctin.video.youtube.YouTubeOAuth;

@Service
class SubscriptionVideoFeed {
    record Clip(String id, String title, String publisher, String channel, Instant published, String duration) {}
    record ChannelOption(String id, String title, boolean pending, boolean hasVideos) {}
    record Result(List<Clip> clips, int channels, boolean loading, String message, List<ChannelOption> channelOptions) {
        public int getPending() { return (int) channelOptions.stream().filter(ChannelOption::pending).count(); }
        public int getProcessed() { return channels - getPending(); }
        public int getWithVideos() { return (int) channelOptions.stream().filter(ChannelOption::hasVideos).count(); }
    }
    private record Cached(Instant fetched, String title, List<Clip> clips) {}

    // A worker owns exactly one account snapshot. Switching accounts retires the whole
    // object, including its cache, backoff and any results still in flight.
    private static final class Account {
        final Map<String, Cached> cache = new LinkedHashMap<>();
        final Map<String, String> titles = new LinkedHashMap<>();
        final Map<String, Instant> attempted = new HashMap<>();
        Instant retry = Instant.EPOCH;
        Instant nextManual = Instant.EPOCH;
        boolean busy;
        volatile Result result;

        Account(boolean connected) {
            result = new Result(List.of(), 0, connected, "", List.of());
        }

        void publish(boolean loading, String message) {
            var clips = cache.values().stream().flatMap(c -> c.clips().stream()).toList();
            var options = titles.entrySet().stream().map(entry -> {
                var id = entry.getKey();
                var title = entry.getValue();
                if ((title == null || title.isBlank() || title.equals(id)) && cache.containsKey(id)) {
                    title = cache.get(id).title();
                }
                var loaded = cache.get(id);
                return new ChannelOption(id, title == null || title.isBlank() ? id : title,
                        loaded == null, loaded != null && !loaded.clips().isEmpty());
            }).toList();
            result = new Result(clips, options.size(), loading, message, options);
        }

        void backoff(Long seconds) {
            retry = Instant.now().plusSeconds(seconds == null ? 900 : Math.clamp(seconds, 900L, 86400L));
        }
    }

    private final YouTubeOAuth oauth;
    private final YouTubeClient client;
    private final Object membershipLock = new Object();
    private volatile Account account;

    SubscriptionVideoFeed(YouTubeOAuth oauth, YouTubeClient client) {
        this.oauth = oauth;
        this.client = client;
        account = new Account(oauth.configured());
    }

    boolean enabled() { return oauth.configured(); }
    Result list() { return account.result; }

    synchronized void connectionChanged() {
        account = new Account(enabled());
        requestRefresh();
    }

    void requestRefresh() {
        var state = claim(true);
        if (state != null) Thread.ofVirtual().name("youtube-subscriptions").start(() -> load(state));
    }

    @Scheduled(initialDelay = 1000, fixedDelay = 900000)
    void refresh() {
        var state = claim(false);
        if (state != null) load(state);
    }

    // Only coordinate ownership here. HTTP calls must not hold this monitor:
    // the user must be able to disconnect even when Google is slow.
    private synchronized Account claim(boolean manual) {
        var state = account;
        if (state.busy || !enabled()) return null;
        var now = Instant.now();
        if (state.cache.values().removeIf(c -> c.fetched().isBefore(now.minusSeconds(86400)))) {
            state.publish(false, state.result.message());
        }
        if (now.isBefore(state.retry) || (manual && now.isBefore(state.nextManual))) return null;
        state.busy = true;
        var previous = state.result;
        state.result = new Result(previous.clips(), previous.channels(), true, "", previous.channelOptions());
        return state;
    }

    private void load(Account state) {
        var now = Instant.now();
        try {
            if (account != state) return;
            var access = oauth.accessToken();
            List<String> ids;
            // Keep the title snapshot paired with the same fully paginated list.
            // Incomplete responses must never be treated as unsubscriptions.
            synchronized (membershipLock) {
                if (account != state) return;
                ids = oauth.subscriptions(access);
                if (account != state) return;
                var titles = oauth.subscriptionTitles();
                state.titles.clear();
                for (var id : ids) state.titles.put(id, titles.getOrDefault(id, id));
            }
            state.cache.keySet().retainAll(state.titles.keySet());
            state.attempted.keySet().retainAll(state.titles.keySet());
            state.publish(true, "");
            // A broken first batch must not starve subscribed channels further down the list.
            var due = ids.stream().filter(id -> !state.cache.containsKey(id)
                    || state.cache.get(id).fetched().isBefore(now.minusSeconds(3600)))
                .sorted(Comparator.comparing(id -> state.attempted.getOrDefault(id, Instant.EPOCH)))
                .limit(10).toList();
            int errors = 0;
            for (var id : due) {
                if (account != state) return;
                state.attempted.put(id, now);
                try {
                    var snapshot = client.fetchSubscribed(id, List.of(), access);
                    var clips = snapshot.videos().stream().map(video -> new Clip(video.id(), video.title(),
                        snapshot.channelTitle(), id, video.publishedAt(), video.duration())).toList();
                    state.cache.put(id, new Cached(now, snapshot.channelTitle(), clips));
                    state.publish(true, "");
                } catch (YouTubeClient.Failure e) {
                    errors++;
                    if (e.kind() == YouTubeClient.Kind.RATE_LIMITED || e.kind() == YouTubeClient.Kind.AUTH
                            || e.retryAfterSeconds() != null) {
                        state.backoff(e.retryAfterSeconds());
                        break;
                    }
                }
            }
            var pending = ids.size() - state.cache.size();
            state.publish(false, errors > 0 ? "Một số kênh chưa cập nhật được. Góc Tin sẽ thử lại."
                : ids.isEmpty() ? "Tài khoản này chưa có kênh đăng ký."
                : pending > 0 ? "Còn " + pending + " kênh chờ tải video trong lượt tiếp theo." : "");
        } catch (YouTubeOAuth.Failure e) {
            if (e.revoked()) {
                state.cache.clear();
                state.titles.clear();
                state.attempted.clear();
            }
            state.backoff(e.retryAfter());
            state.publish(false, e.getMessage());
        } catch (RuntimeException unexpected) {
            // Never expose payloads, tokens or transport exceptions in the UI.
            state.backoff(null);
            state.publish(false, "Không thể cập nhật đăng ký YouTube. Góc Tin sẽ thử lại.");
        } finally {
            synchronized (this) {
                state.nextManual = Instant.now().plusSeconds(30);
                state.busy = false;
            }
        }
    }
}
