package goctin.reader;

import java.io.IOException;
import java.util.List;
import org.springframework.stereotype.Service;
import goctin.ResourceNotFoundException;
import goctin.content.ContentRepository;
import goctin.source.ArticlePage;
import goctin.source.CatalogService;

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

    List<ArticlePage.Block> paragraphs(long id) {
        var item = content.findByIdAndPlatformAndAvailableTrue(id, "NEWS")
            .orElseThrow(ResourceNotFoundException::new);
        if (catalog.isDemo()) return page.demo(item.getOriginalUrl());
        try {
            return page.load(item.getOriginalUrl());
        } catch (IOException | IllegalArgumentException e) {
            return List.of();
        }
    }
}
