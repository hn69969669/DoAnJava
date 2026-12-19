package vn.goctin.source;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "source_target")
public class SourceTarget {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "catalog_key", nullable = false, unique = true)
    private String catalogKey;
    private String publisher;
    private String connector = "RSS";
    private String label;
    private String locator;
    private String status = "NEW";
    private Instant lastAttempt;
    private Instant lastSuccess;
    private String lastMessage;

    protected SourceTarget() {}
    SourceTarget(String catalogKey) { this.catalogKey = catalogKey; }
    void configure(FeedCatalog.Entry entry) {
        publisher = entry.publisher();
        label = entry.label();
        if (locator != null && !locator.equals(entry.locator())) {
            status = "NEW";
            lastAttempt = null;
            lastSuccess = null;
            lastMessage = null;
        }
        locator = entry.locator();
    }
    void started(Instant at) { lastAttempt = at; }
    void success(Instant at, String message) {
        lastSuccess = at;
        status = "OK";
        lastMessage = message;
    }
    void failed(String message) {
        status = "ERROR";
        lastMessage = message;
    }
    public Long getId() { return id; }
    public String getCatalogKey() { return catalogKey; }
    public String getPublisher() { return publisher; }
    public String getLabel() { return label; }
    public String getStatus() { return status; }
    public Instant getLastAttempt() { return lastAttempt; }
    public Instant getLastSuccess() { return lastSuccess; }
    public String getLastMessage() { return lastMessage; }
}
