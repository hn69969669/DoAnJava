package vn.goctin.source;

import org.junit.jupiter.api.Test;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;
import static org.assertj.core.api.Assertions.*;

class RssReaderTest {
    @Test void canonicalUrlDropsOnlyKnownTrackingAndFragment() {
        assertThat(key("https://EXAMPLE.org:443/ABC?id=123&utm_medium=rss#some"))
            .isEqualTo(key("https://example.org/ABC?id=123"));
        assertThat(key("https://example.org/ABC?id=123"))
            .isNotEqualTo(key("https://example.org/ABC?id=456"))
            .isNotEqualTo(key("https://example.org/abc?id=123"))
            .isNotEqualTo(key("http://example.org/ABC?id=123"));
    }

    @Test void stripsHtmlRejectsInvalidLinksAndPreservesMissingDate() throws Exception {
        var parsed = new RssReader().parse("""
            <rss version="2.0"><channel><title>Kiểm thử</title><link>https://example.org/</link>
            <description>Kiểm thử</description>
            <item><title>Java</title><link>https://example.org/java</link>
              <description><![CDATA[<p>Giới thiệu <b>Java</b> &amp; RSS</p><script>ignore</script>]]></description></item>
            <item><title>Không nhập</title><link>javascript:ignore()</link></item>
            </channel></rss>
            """.getBytes(StandardCharsets.UTF_8));
        assertThat(parsed.skipped()).isEqualTo(1);
        assertThat(parsed.items()).singleElement().satisfies(item -> {
            assertThat(item.excerpt()).isEqualTo("Giới thiệu Java & RSS");
            assertThat(item.date()).isNull();
        });
    }

    @Test void rejectsDocumentTypesMalformedXmlAndOversizedFeeds() {
        var reader = new RssReader();
        assertThatThrownBy(() -> reader.parse("""
            <!DOCTYPE rss><rss version="2.0"><channel/></rss>
            """.getBytes(StandardCharsets.UTF_8))).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> reader.parse("<html>".getBytes(StandardCharsets.UTF_8))).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> reader.parse(new byte[2 * 1024 * 1024 + 1]))
            .isInstanceOf(IOException.class).hasMessageContaining("2 MiB");
    }

    @Test void readsGzipWithTheSameLimitAfterDecompression() throws Exception {
        var reader = new RssReader();
        var feed = """
            <rss version="2.0"><channel><title>RSS gzip</title><link>https://example.org/</link>
            <description>Kiểm thử</description><item><title>Góc Tin</title><link>https://example.org/tin</link></item>
            </channel></rss>
            """.getBytes(StandardCharsets.UTF_8);
        assertThat(reader.decode(gzip(feed), "gzip").items()).singleElement()
            .satisfies(item -> assertThat(item.title()).isEqualTo("Góc Tin"));
        assertThatThrownBy(() -> reader.decode(gzip(new byte[2 * 1024 * 1024 + 1]), "gzip"))
            .isInstanceOf(IOException.class).hasMessageContaining("2 MiB");
    }

    private static byte[] gzip(byte[] input) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zipped = new GZIPOutputStream(bytes)) { zipped.write(input); }
        return bytes.toByteArray();
    }

    private static String key(String url) { return RssReader.urlKey(URI.create(url)); }
    @org.junit.jupiter.api.Test
    void normalizesPublisherDateAndSkipsRelatedLinks() throws Exception {
        var xml = """
            <rss version="2.0"><channel><title>News</title><link>https://nhandan.vn/</link>
            <description>News</description><item><title>Test</title><link>https://nhandan.vn/test.html</link>
            <pubDate>Tue, 15 Dec 2026 16:11:09 +07:00</pubDate>
            <description><![CDATA[<img src="https://cdn.nhandan.vn/test.jpg"><p>Đầu</p><div><ul><li>Khác</li></ul></div>]]></description>
            </item></channel></rss>
            """;
        var row = new RssReader().parse(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8)).items().getFirst();
        org.assertj.core.api.Assertions.assertThat(row.date()).isEqualTo(java.time.Instant.parse("2026-12-15T09:11:09Z"));
        org.assertj.core.api.Assertions.assertThat(row.excerpt()).isEqualTo("Đầu");
        org.assertj.core.api.Assertions.assertThat(row.cover()).isEqualTo("https://cdn.nhandan.vn/test.jpg");
    }
}
