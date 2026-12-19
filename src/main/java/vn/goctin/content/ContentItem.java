package vn.goctin.content;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "content_item")
public class ContentItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String platform = "NEWS";
    private String itemType = "ARTICLE";
    @Column(unique = true, nullable = false)
    private String identityKey;
    @ElementCollection
    @CollectionTable(name = "rss_article_url", joinColumns = @JoinColumn(name = "item_id"))
    @Column(name = "url_key", length = 64, nullable = false)
    private Set<String> rssUrlKeys = new HashSet<>();
    private String nativeId;
    private String publisher;
    private String author;
    private String title;
    @Column(name = "language", length = 2, nullable = false)
    private String language = "vi";
    private String excerpt;
    private String originalUrl;
    @Column(length = 2048)
    private String coverUrl;
    public String getCoverUrl() { return coverUrl; }
    public void updateCover(String url) { if (url != null) coverUrl = url; }
    private String linkedUrl;
    private Instant publishedAt;
    private Instant firstSeen;
    @Column(insertable = false, updatable = false)
    private Instant feedTime;
    private Instant updatedAt;
    private boolean available = true;

    protected ContentItem() {}
    public ContentItem(String identityKey, String publisher, String originalUrl, Instant now) {
        this(identityKey, publisher, originalUrl, now, "vi");
    }
    public ContentItem(String identityKey, String publisher, String originalUrl, Instant now, String language) {
        if (!"vi".equals(language) && !"en".equals(language)) throw new IllegalArgumentException("Ngôn ngữ bài không hợp lệ.");
        this.language = language;
        this.identityKey = identityKey;
        rssUrlKeys.add(identityKey);
        this.publisher = publisher;
        this.originalUrl = originalUrl;
        firstSeen = now;
        updatedAt = now;
    }
    public void enrich(String title, String excerpt, String author, Instant date, Instant now) {
        boolean changed = false;
        if (this.title == null && title != null) { this.title = title; changed = true; }
        if (excerpt != null && (this.excerpt == null || this.excerpt.startsWith(excerpt + " "))) { this.excerpt = excerpt; changed = true; }
        if (this.author == null && author != null) { this.author = author; changed = true; }
        if (publishedAt == null && date != null) { publishedAt = date; changed = true; }
        if (changed) updatedAt = now;
    }
    public void rememberRssUrl(String urlKey, String originalUrl, Instant now) {
        rssUrlKeys.add(urlKey);
        this.originalUrl = originalUrl;
        this.updatedAt = now;
    }
    public Long getId() { return id; }
    public String getIdentityKey() { return identityKey; }
    public String getPublisher() { return publisher; }
    public String getTitle() { return title; }
    public String getLanguage() { return language; }
    public String getExcerpt() { return excerpt; }
    public String getOriginalUrl() { return originalUrl; }
    public Instant getPublishedAt() { return publishedAt; }
}
