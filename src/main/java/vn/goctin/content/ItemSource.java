package vn.goctin.content;

import jakarta.persistence.*;
import vn.goctin.source.SourceTarget;

@Entity
@Table(name = "item_source")
public class ItemSource {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ContentItem item;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private SourceTarget source;
    private String feedId;

    protected ItemSource() {}
    public ItemSource(ContentItem item, SourceTarget source, String feedId) {
        this.item = item;
        this.source = source;
        this.feedId = feedId;
    }
    public ContentItem getItem() { return item; }
    public SourceTarget getSource() { return source; }
    public String getFeedId() { return feedId; }
    public void rememberFeedId(String value) { if (feedId == null) feedId = value; }
}
