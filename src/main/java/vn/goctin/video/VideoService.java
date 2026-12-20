package vn.goctin.video;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.reader.ReaderRules;
import vn.goctin.source.CatalogService;
import vn.goctin.video.youtube.YouTubeClient;

@Service
public class VideoService {
    private static final int PAGE_SIZE = 24;
    private static final Logger log = LoggerFactory.getLogger(VideoService.class);
    private final boolean libraryEnabled;
    private final VideoWriter writer;
    private final SubscriptionVideoFeed subscriptionVideoFeed;
    private final VideoRepository repository;
    private final YouTubeClient client;
    private final CatalogService catalog;
    private final ReaderRules rules;

    VideoService(SubscriptionVideoFeed subscriptionVideoFeed, VideoWriter writer, VideoRepository repository,
                 YouTubeClient client, CatalogService catalog, ReaderRules rules,
                 org.springframework.core.env.Environment environment) {
        libraryEnabled = environment.matchesProfiles("demo", "m4");
        this.subscriptionVideoFeed = subscriptionVideoFeed;
        this.writer = writer;
        this.repository = repository;
        this.client = client;
        this.catalog = catalog;
        this.rules = rules;
    }

    boolean libraryEnabled() { return libraryEnabled; }

    boolean configured() {
        return client.configured();
    }

    public boolean personal() {
        return subscriptionVideoFeed.enabled();
    }

    public boolean hasAvailableVideos() {
        return libraryEnabled && repository.visibleCount(VideoWriter.now().minusDays(VideoWriter.RETENTION_DAYS)) > 0;
    }

    // Both subscription clips and manually added videos expose title and channel name.
    // Never filter the stored snapshot: changing scope must restore clips without another sync.
    SubscriptionVideoFeed.Result discover() {
        var selection = rules.youtubeRules();
        var snapshot = subscriptionVideoFeed.list();
        if (selection.isEmpty() || snapshot.clips().isEmpty()) return snapshot;
        var clips = snapshot.clips().stream()
            .filter(clip -> ReaderRules.decide(clip.title(), clip.publisher(), selection).show()).toList();
        var message = snapshot.message();
        if (clips.isEmpty()) {
            message = ("Không có video khớp bộ lọc từ khóa. " + message).strip();
        }
        return new SubscriptionVideoFeed.Result(clips, snapshot.channels(), snapshot.loading(), message,
            snapshot.channelOptions());
    }

    @Transactional(readOnly = true)
    public List<VideoRepository.Video> recentVideos(List<ReaderRules.Rule> selection) {
        if (!libraryEnabled) return List.of();
        var cutoff = VideoWriter.now().minusDays(VideoWriter.RETENTION_DAYS);
        if (selection.isEmpty()) return repository.videos(cutoff, PAGE_SIZE, 0);
        return repository.videos(cutoff, matchingIds(cutoff, selection, PAGE_SIZE));
    }

    private List<Long> matchingIds(OffsetDateTime cutoff, List<ReaderRules.Rule> selection, long limit) {
        try (var rows = repository.candidates(cutoff)) {
            return rows.filter(video -> ReaderRules.decide(video.title(), video.publisher(), selection).show())
                .limit(limit).map(VideoRepository.Candidate::id).toList();
        }
    }

    record Library(Page<VideoRepository.Video> page, boolean filtered, long hidden) {}

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    Library library(int requested) {
        var cutoff = VideoWriter.now().minusDays(VideoWriter.RETENTION_DAYS);
        var selection = rules.youtubeRules();
        long available = repository.visibleCount(cutoff);
        if (selection.isEmpty()) {
            var page = pageFor(requested, available);
            var rows = repository.videos(cutoff, PAGE_SIZE, page.getOffset());
            return new Library(new PageImpl<>(rows, page, available), false, 0);
        }
        // Only read full descriptions for the requested page, after filtering and clamping.
        var ids = matchingIds(cutoff, selection, available);
        var page = pageFor(requested, ids.size());
        var pageIds = ids.stream().skip(page.getOffset()).limit(PAGE_SIZE).toList();
        var rows = repository.videos(cutoff, pageIds);
        return new Library(new PageImpl<>(rows, page, ids.size()), true, available - ids.size());
    }

    private static PageRequest pageFor(int requested, long total) {
        long lastPage = Math.max(0, Math.ceilDiv(total, PAGE_SIZE) - 1);
        return PageRequest.of((int) Math.min(Math.max(requested, 0), lastPage), PAGE_SIZE);
    }

    List<VideoRepository.Channel> channels() {
        return repository.channels();
    }

    synchronized String sync(String channel) throws IOException {
        boolean demo = catalog.isDemo();
        String id = demo ? DemoVideos.CHANNEL : channel.strip();
        if (!demo && !client.configured()) return "Chưa đặt YOUTUBE_API_KEY. Không gửi yêu cầu mạng.";
        if (!YouTubeClient.validChannelId(id)) return "Nhập Channel ID công khai, bắt đầu bằng UC và dài 24 ký tự.";
        return refresh(id, demo).message();
    }

    void refreshSavedChannels() {
        if (catalog.isDemo() || !client.configured()) return;
        for (var channel : repository.channels()) {
            try {
                if (!refreshIfStillSaved(channel.id())) return;
            } catch (IOException | RuntimeException ex) {
                log.warn("Đã dừng lượt cập nhật tự động YouTube; hãy thử lại ở trang Video.");
                return;
            }
        }
    }

    private synchronized boolean refreshIfStillSaved(String id) throws IOException {
        if (!client.configured()) return false;
        // Removal and refresh use the same monitor; do not recreate a channel removed after this batch began.
        if (repository.channels().stream().noneMatch(channel -> channel.id().equals(id))) return true;
        return !refresh(id, false).stopBatch();
    }

    private RefreshResult refresh(String id, boolean demo) throws IOException {
        if (!writer.begin(id, demo)) return new RefreshResult("Nguồn đang chờ lần thử tiếp theo hoặc đã đủ tối đa 5 kênh.", false);
        try {
            var snapshot = demo ? DemoVideos.load() : client.fetch(id, repository.videoIds(id));
            writer.apply(snapshot, demo);
            return new RefreshResult("Đã cập nhật " + snapshot.videos().size() + " video.", false);
        } catch (YouTubeClient.Failure e) {
            writer.failure(id, e.getMessage(), e.retryAfterSeconds());
            boolean stopBatch = e.retryAfterSeconds() != null || switch (e.kind()) {
                case AUTH, CONFIG, RATE_LIMITED, TEMPORARY -> true;
                default -> false;
            };
            return new RefreshResult(e.getMessage(), stopBatch);
        }
    }

    private record RefreshResult(String message, boolean stopBatch) {}

    synchronized String remove(String channel) {
        String id = catalog.isDemo() ? DemoVideos.CHANNEL : channel.strip();
        if (!YouTubeClient.validChannelId(id)) return "Channel ID không hợp lệ.";
        writer.removeChannel(id);
        return "Đã gỡ kênh và dữ liệu video lưu trên máy.";
    }
    // Wait for manual refresh to commit its new timestamps before deleting old metadata.
    synchronized void purge() {
        writer.purge();
    }
}
