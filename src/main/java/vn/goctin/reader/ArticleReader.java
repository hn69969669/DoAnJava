package vn.goctin.reader;

import java.io.IOException;
import java.util.List;
import org.springframework.stereotype.Service;
import vn.goctin.ResourceNotFoundException;
import vn.goctin.content.ContentRepository;
import vn.goctin.content.ContentItem;
import vn.goctin.source.ArticlePage;
import vn.goctin.source.CatalogService;

@Service
class ArticleReader {
    private final ContentRepository content;
    private final CatalogService catalog;
    private final ArticlePage page;

    ArticleReader(ContentRepository content, CatalogService catalog, ArticlePage page) {
        this.content = content;
        this.catalog = catalog;
        this.page = page;
    }

    record ReaderText(String title, String excerpt, String language, String publisher, String originalUrl) {}

    ReaderText readerText(long id) {
        var item = availableArticle(id);
        return new ReaderText(item.getTitle(), item.getExcerpt(), item.getLanguage(),
            item.getPublisher(), catalog.isDemo() ? null : item.getOriginalUrl());
    }

    private ContentItem availableArticle(long id) {
        return content.findByIdAndPlatformAndAvailableTrue(id, "NEWS")
            .orElseThrow(ResourceNotFoundException::new);
    }

    List<ArticlePage.Block> paragraphs(long id) {
        var item = availableArticle(id);
        if ("en".equals(item.getLanguage())) return List.of();
        if (catalog.isDemo()) return page.demo(item.getOriginalUrl());
        try {
            return page.load(item.getOriginalUrl());
        } catch (IOException | IllegalArgumentException e) {
            return List.of();
        }
    }
}
