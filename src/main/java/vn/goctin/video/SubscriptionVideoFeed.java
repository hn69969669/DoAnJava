package vn.goctin.video;

import java.time.Instant;
import java.time.Clock;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Profile;
import org.springframework.context.annotation.Configuration;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import vn.goctin.video.youtube.YouTubeClient;
import vn.goctin.video.youtube.YouTubeOAuth;

// Subscription polling must run even when the user disables automatic RSS refresh.
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("!demo & !test & !m4")
class SubscriptionScheduling {}

@Service
class SubscriptionVideoFeed {
    record Clip(String id, String title, String publisher, String channel, Instant published, String duration) {
        public String durationLabel() { return VideoRepository.durationLabel(duration); }
    }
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
        boolean needsAuthorization;
        volatile Result result;
        YouTubeOAuth.Owner owner;
        String ticket;
        long revision;
        void retire() {
            cache.clear();
            titles.clear();
            attempted.clear();
            owner = null;
            ticket = null;
            publish(false, "Cần xác minh lại kết nối Google.");
        }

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

        void backoff(Instant now, Long seconds) {
            long delay = seconds == null ? 900 : Math.max(900, seconds);
            retry = delay >= Instant.MAX.getEpochSecond() - now.getEpochSecond() ? Instant.MAX : now.plusSeconds(delay);
        }
    }

    private final Clock clock;
    private final YouTubeOAuth oauth;
    private final YouTubeClient client;
    private final Object membershipLock = new Object();
    private volatile Account account;

    @org.springframework.beans.factory.annotation.Autowired
    SubscriptionVideoFeed(YouTubeOAuth oauth, YouTubeClient client) {
        this(oauth, client, Clock.systemUTC());
    }

    SubscriptionVideoFeed(YouTubeOAuth oauth, YouTubeClient client, Clock clock) {
        this.clock = clock;
        this.oauth = oauth;
        this.client = client;
        account = new Account(oauth.configured());
    }

    boolean enabled() { return oauth.configured(); }
    record Verified(YouTubeOAuth.Owner owner, String ticket, Result snapshot) {}

    synchronized Verified verified() {
        var state = account;
        if (state.owner == null || !enabled() || state.revision != oauth.revision() || !oauth.currentConnection()) return null;
        return new Verified(state.owner, state.ticket, state.result);
    }

    synchronized Result list() {
        if (account.owner != null && verified() == null) {
            return new Result(List.of(), 0, false, "Đã đổi kết nối. Hãy mở lại ứng dụng.", List.of());
        }
        return account.result;
    }

    // Do not allow a connection change between checking a form and committing its transaction.
    synchronized <T> T withAccount(String ticket, java.util.function.Function<Verified,T> work) {
        synchronized (oauth) {
            var current = verified();
            if (current == null || !current.ticket().equals(ticket)) throw new VideoChoices.StaleConnection();
            return work.apply(current);
        }
    }

    synchronized void connectionChanged() {
        account = new Account(enabled());
        requestRefresh();
    }

    synchronized String requestRefresh() {
        var state = account;
        String reason = claim(state, true);
        if (reason != null) return reason;
        Thread.ofVirtual().name("youtube-subscriptions").start(() -> load(state, true));
        return "Đang kiểm tra danh sách đăng ký. Xem tiến độ trong Dành cho bạn.";
    }

    @Scheduled(initialDelay = 1000, fixedDelay = 900000)
    void refresh() {
        Account state;
        synchronized (this) {
            state = account;
            if (claim(state, false) != null) return;
        }
        load(state, false);
    }

    // Called under this monitor. Never hold it during a provider request.
    private String claim(Account state, boolean manual) {
        if (!enabled()) return "Kết nối với Google để cập nhật các kênh đã đăng ký.";
        if (state.busy) return "Đang cập nhật danh sách đăng ký. Không cần bấm lại.";
        var now = clock.instant();
        if (now.isBefore(state.retry)) {
            if (state.needsAuthorization) return state.result.message();
            return "Chưa gửi yêu cầu mới. Góc Tin sẽ tự thử lại sau thời gian chờ (còn "
                    + (state.retry.getEpochSecond() - now.getEpochSecond() + 1) + " giây).";
        }
        if (manual && now.isBefore(state.nextManual)) {
            return "Vừa cập nhật. Hãy thử lại sau " + (state.nextManual.getEpochSecond() - now.getEpochSecond() + 1) + " giây.";
        }
        state.busy = true;
        var previous = state.result;
        state.result = new Result(previous.clips(), previous.channels(), true, "", previous.channelOptions());
        return null;
    }

    private void load(Account state, boolean manual) {
        var now = clock.instant();
        try {
            if (account != state) return;
            long revision = oauth.revision();
            var access = oauth.accessToken();
            var owner = oauth.owner(access);
            synchronized (this) {
                if (account != state || oauth.revision() != revision) return;
                if (state.owner == null || !state.owner.id().equals(owner.id()) || state.revision != revision) {
                    state.retire();
                    state.ticket = UUID.randomUUID().toString();
                }
                state.needsAuthorization = false;
                state.owner = owner;
                state.revision = revision;
                state.publish(true, "");
            }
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
            state.cache.values().removeIf(c -> c.fetched().isBefore(now.minusSeconds(86400)));
            state.attempted.keySet().retainAll(state.titles.keySet());
            state.publish(true, "");
            // A broken first batch must not starve subscribed channels further down the list.
            // A button press checks membership, but cannot refetch the same videos on every click.
            var cutoff = now.minusSeconds(manual ? 300 : 3600);
            var due = ids.stream().filter(id -> !state.cache.containsKey(id)
                    || !state.cache.get(id).fetched().isAfter(cutoff))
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
                    if (e.kind() == YouTubeClient.Kind.AUTH) {
                        synchronized (this) { state.retire(); state.needsAuthorization = true; }
                        state.backoff(clock.instant(), e.retryAfterSeconds());
                        state.publish(false, "Không còn quyền đọc video. Hãy kết nối lại Google.");
                        return;
                    }
                    if (e.kind() == YouTubeClient.Kind.RATE_LIMITED
                            || e.retryAfterSeconds() != null) {
                        state.backoff(clock.instant(), e.retryAfterSeconds());
                        break;
                    }
                }
            }
            var pending = ids.size() - state.cache.size();
            state.publish(false, errors > 0 ? "Một số kênh chưa cập nhật được. Góc Tin sẽ thử lại."
                : ids.isEmpty() ? "Tài khoản này chưa có kênh đăng ký."
                : pending > 0 ? "Còn " + pending + " kênh chờ tải video trong lượt tiếp theo." : manual && due.isEmpty()
                    ? "Đã kiểm tra đăng ký. Video vừa tải trong 5 phút qua được giữ lại."
                    : manual ? "Đã kiểm tra đăng ký và cập nhật video của " + due.size() + " kênh." : "");
        } catch (YouTubeOAuth.Failure e) {
            state.needsAuthorization = e.revoked();
            if (e.revoked()) {
                synchronized (this) { state.retire(); state.needsAuthorization = true; }
            }
            state.backoff(clock.instant(), e.retryAfter());
            state.publish(false, e.revoked() ? e.getMessage()
                    : e.getMessage() + " Góc Tin sẽ tự thử lại sau thời gian chờ.");
        } catch (RuntimeException unexpected) {
            // Never expose payloads, tokens or transport exceptions in the UI.
            state.needsAuthorization = false;
            state.backoff(clock.instant(), null);
            state.publish(false, "Không thể cập nhật đăng ký YouTube. Góc Tin sẽ thử lại.");
        } finally {
            synchronized (this) {
                if (manual) state.nextManual = clock.instant().plusSeconds(30);
                state.busy = false;
            }
        }
    }
}
