package goctin.video;

import java.io.IOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import goctin.source.CatalogService;
import goctin.video.youtube.YouTubeClient;

@Service
public class VideoService {
    private static final int PAGE_SIZE = 24;
    private static final Logger log = LoggerFactory.getLogger(VideoService.class);
    private final VideoWriter writer;
    private final SubscriptionVideoFeed subscriptionVideoFeed;
    public boolean personal() { return subscriptionVideoFeed.enabled(); }
    private final VideoRepository repository;
    private final YouTubeClient client;
    private final CatalogService catalog;

    VideoService(SubscriptionVideoFeed subscriptionVideoFeed, VideoWriter writer, VideoRepository repository, YouTubeClient client, CatalogService catalog) {
        this.subscriptionVideoFeed = subscriptionVideoFeed;
        this.writer = writer;
        this.repository = repository;
        this.client = client;
        this.catalog = catalog;
    }

    boolean configured() {
        return client.configured();
    }

    public List<VideoRepository.Video> recentVideos() {
        return repository.videos(VideoWriter.now().minusDays(VideoWriter.RETENTION_DAYS), PAGE_SIZE, 0);
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    Page<VideoRepository.Video> library(int requested) {
        var cutoff = VideoWriter.now().minusDays(VideoWriter.RETENTION_DAYS);
        long total = repository.visibleCount(cutoff);
        long lastPage = Math.max(0, Math.ceilDiv(total, PAGE_SIZE) - 1);
        var page = PageRequest.of((int) Math.min(Math.max(requested, 0), lastPage), PAGE_SIZE);
        return new PageImpl<>(repository.videos(cutoff, page.getPageSize(), page.getOffset()), page, total);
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
