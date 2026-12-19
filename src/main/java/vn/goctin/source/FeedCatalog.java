package vn.goctin.source;

import org.springframework.boot.context.properties.ConfigurationProperties;
import java.net.URI;
import java.util.*;

@ConfigurationProperties("app.catalog")
public record FeedCatalog(List<Entry> rss) {
    public FeedCatalog {
        rss = List.copyOf(rss);
        if (rss.isEmpty() || rss.stream().map(Entry::key).distinct().count() != rss.size()) {
            throw new IllegalArgumentException("Danh mục RSS phải có key duy nhất.");
        }
    }
    public record Entry(String key, String publisher, String label, URI url, URI catalogUrl, String fixture, String language) {
        public Entry {
            language = language == null ? "vi" : language;
            if (!Set.of("vi", "en").contains(language)) {
                throw new IllegalArgumentException("Ngôn ngữ RSS không hợp lệ.");
            }
            if (key == null || !key.matches("[a-z0-9-]{1,100}") || publisher == null || publisher.isBlank()
                    || label == null || label.isBlank() || publisher.length() > 150 || label.length() > 150
                    || (url == null) == (fixture == null)) {
                throw new IllegalArgumentException("Mục catalog RSS không hợp lệ.");
            }
            if (url != null && (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null
                    || url.getRawUserInfo() != null || url.getRawFragment() != null || url.toString().length() > 2048)) {
                throw new IllegalArgumentException("URL RSS không hợp lệ.");
            }
            if (fixture != null && !fixture.matches("(technology|home)\\.xml")) {
                throw new IllegalArgumentException("Tệp demo không hợp lệ.");
            }
        }
        String locator() { return fixture != null ? "classpath:demo/rss/" + fixture : url.toString(); }
    }
}
