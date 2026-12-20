package vn.goctin.reader;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import vn.goctin.ResourceNotFoundException;
import vn.goctin.content.ContentItem;
import vn.goctin.content.ContentRepository;
import vn.goctin.source.ArticlePage;
import vn.goctin.source.CatalogService;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ArticleReaderTest {
    private final ContentRepository content = mock(ContentRepository.class);
    private final ArticlePage page = mock(ArticlePage.class);
    private final ArticleReader reader = new ArticleReader(content, mock(CatalogService.class), page);

    private ContentItem article(String language) {
        var item = new ContentItem("test", "Tòa soạn", "https://example.invalid/article", Instant.EPOCH, language);
        item.enrich("Bài thử", "Tóm tắt", null, Instant.EPOCH, Instant.EPOCH);
        when(content.findByIdAndPlatformAndAvailableTrue(1L, "NEWS")).thenReturn(Optional.of(item));
        return item;
    }

    @Test void keepsOriginalAndExcerptWhenPublisherTimesOut() throws Exception {
        var item = article("vi");
        when(page.load(item.getOriginalUrl())).thenThrow(new IOException("timeout"));
        var result = reader.read(1L);
        assertThat(result.item()).isSameAs(item);
        assertThat(result.blocks()).isEmpty();
        assertThat(result.showExcerpt()).isTrue();
    }

    @Test void keepsImagesAndAvoidsRepeatingTheSummaryInTheFirstParagraph() throws Exception {
        var item = article("vi");
        var blocks = List.of(new ArticlePage.Block("p", "Tóm tắt và nội dung", null, null),
            new ArticlePage.Block("image", "Ảnh", "https://example.invalid/image", "Chú thích"));
        when(page.load(item.getOriginalUrl())).thenReturn(blocks);
        var result = reader.read(1L);
        assertThat(result.showExcerpt()).isFalse();
        assertThat(result.blocks()).containsExactlyElementsOf(blocks);
    }

    @Test void englishSummaryDoesNotContactPublisher() {
        article("en");
        assertThat(reader.read(1L).showExcerpt()).isTrue();
        verifyNoInteractions(page);
    }

    @Test void unavailableArticleCannotBeFetchedEvenByAnOldLink() {
        assertThatThrownBy(() -> reader.read(1L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(page);
    }
}
