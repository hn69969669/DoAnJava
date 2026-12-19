package vn.goctin.source;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.content.*;
import java.time.Instant;

@Service
class FeedImport {
    private final SourceRepository sources;
    private final ContentRepository content;
    private final ItemSourceRepository links;
    private final CatalogService catalog;

    FeedImport(SourceRepository sources, ContentRepository content, ItemSourceRepository links, CatalogService catalog) {
        this.sources = sources;
        this.content = content;
        this.links = links;
        this.catalog = catalog;
    }

    @Transactional
    public void attempt(long sourceId) { sources.findById(sourceId).orElseThrow().started(Instant.now()); }

    @Transactional
    public void fail(long sourceId, String message) { sources.findById(sourceId).orElseThrow().failed(message); }

    @Transactional
    public boolean persist(long sourceId, RssReader.Batch batch) {
        var source = sources.findById(sourceId).orElseThrow();
        var now = Instant.now();
        var language = catalog.entry(source).language();
        int added = 0;
        int conflicts = 0;
        for (var row : batch.items()) {
            var byUrl = content.findByRssUrlKey(row.key()).orElse(null);
            var byGuid = row.feedId() == null ? null : links.findBySourceIdAndFeedId(sourceId, row.feedId()).orElse(null);
            if (byGuid != null && byUrl != null && !byGuid.getItem().getId().equals(byUrl.getId())) {
                conflicts++;
                continue;
            }
            var item = byGuid != null ? byGuid.getItem() : byUrl;
            var link = byGuid;
            if (link == null && item != null) {
                link = links.findByItemIdAndSourceId(item.getId(), sourceId).orElse(null);
                if (link != null && row.feedId() != null && link.getFeedId() != null
                        && !row.feedId().equals(link.getFeedId())) {
                    conflicts++;
                    continue;
                }
            }
            if (item == null) {
                item = content.save(new ContentItem(row.key(), source.getPublisher(), row.url(), now, language));
                added++;
            } else if (byGuid != null && byUrl == null) {
                item.rememberRssUrl(row.key(), row.url(), now);
            }
            item.updateCover(row.cover());
            item.enrich(row.title(), row.excerpt(), row.author(), row.date(), now);
            if (link == null) links.save(new ItemSource(item, source, row.feedId()));
            else link.rememberFeedId(row.feedId());
        }
        if (batch.received() > 0 && batch.items().size() == conflicts) {
            source.failed("Không có mục hợp lệ trong %d mục: %d mục thiếu nội dung hoặc liên kết an toàn, %d xung đột định danh."
                .formatted(batch.received(), batch.skipped(), conflicts));
            return false;
        }
        source.success(Instant.now(), "Đọc %d mục, thêm %d bài mới, bỏ qua %d mục, %d xung đột."
            .formatted(batch.received(), added, batch.skipped(), conflicts));
        return true;
    }
}
