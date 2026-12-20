package vn.goctin.source;

import vn.goctin.content.ContentRepository;
import vn.goctin.content.ItemSourceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:english-rss;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class EnglishRssTest {
    @Autowired CatalogService catalog;
    @Autowired FeedImport importer;
    @Autowired ContentRepository items;
    @Autowired ItemSourceRepository links;

    @Test
    void importsEnglishByCatalogAndPreservesStarterAndCanonicalIdentity() throws Exception {
        assertThat(catalog.starterTargets()).extracting(SourceTarget::getCatalogKey)
                .containsExactly("vnexpress-technology", "thanhnien-technology", "dantri-technology", "nhandan-technology");
        var nasa = catalog.targets().stream().filter(s -> s.getCatalogKey().equals("nasa-news")).findFirst().orElseThrow();
        var nist = catalog.targets().stream().filter(s -> s.getCatalogKey().equals("nist-news")).findFirst().orElseThrow();
        var parsed = new RssReader().parse("""
            <rss version="2.0"><channel><title>Example</title><description>News</description><link>https://example.org/</link>
            <item><title>Science &amp; Engineering</title><link>https://example.org/a</link><description><![CDATA[<p>Test result.</p>]]></description></item>
            </channel></rss>
            """.getBytes(StandardCharsets.UTF_8));
        assertThat(importer.persist(nasa.getId(), parsed)).isTrue();
        var article = items.findByRssUrlKey(parsed.items().getFirst().key()).orElseThrow();
        assertThat(article.getLanguage()).isEqualTo("en");
        assertThat(article.getExcerpt()).isEqualTo("Test result.");
        assertThat(importer.persist(nist.getId(), parsed)).isTrue();
        assertThat(importer.persist(nist.getId(), parsed)).isTrue();
        assertThat(items.count()).isEqualTo(1L);
        assertThat(links.findByItemIdAndSourceId(article.getId(), nasa.getId())).isPresent();
        assertThat(links.findByItemIdAndSourceId(article.getId(), nist.getId())).isPresent();
    }
}
