package vn.goctin.source;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.InvalidInputException;
import vn.goctin.content.ContentRepository;
import vn.goctin.content.ContentItem;
import vn.goctin.reader.ItemStates;
import vn.goctin.reader.ReaderFeed;
import vn.goctin.reader.ReaderRules;
import vn.goctin.session.ReadingSessions;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:qa-regression;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
@Transactional
class QueueRegressionTest {
    @Autowired CatalogService catalog;
    @Autowired SourceRepository sources;
    @Autowired FeedImport importer;
    @MockitoSpyBean ContentRepository content;
    @Autowired Subscriptions subscriptions;
    @Autowired ReadingSessions sessions;
    @Autowired ReaderFeed feed;
    @Autowired ReaderRules rules;
    @Autowired ItemStates states;
    @Autowired JdbcClient jdbc;

    @ParameterizedTest
    @ValueSource(ints={1,5,6,10,20})
    void sessionFitsEachAllowedLimit(int limit) {
        long source=sourceId();
        subscriptions.set(source,true);
        var batch=IntStream.range(0,22).mapToObj(i -> row("limit-"+i,"seed-"+i,"Bài "+i)).toList();
        importer.persist(source,new RssReader.Batch(batch,0,batch.size()));
        long id=sessions.start(limit).orElseThrow();
        assertThat(sessions.get(id).entries()).hasSize(limit);
        assertThat(sessions.active()).contains(id);
    }

    @ParameterizedTest
    @ValueSource(ints={0,21})
    void rejectsUnsupportedLimits(int limit) {
        assertThatThrownBy(() -> sessions.start(limit)).isInstanceOf(InvalidInputException.class);
        assertThat(sessions.active()).isEmpty();
    }

    @Test void sameHeadlineDoesNotMergeIndependentUrlsAndBusySourceMayFillTheSession() {
        long a = sourceId(), b = catalog.targets().get(1).getId();
        subscriptions.set(a, true);
        subscriptions.set(b, true);
        var other = row("independent", "other", "Cùng sự kiện");
        importRows(b, other);
        var batch = IntStream.range(0, 6).mapToObj(i -> row("rush-" + i, "story-" + i, "Cùng sự kiện"))
            .toArray(RssReader.Item[]::new);
        importRows(a, batch);
        importRows(a, batch);
        importRows(b, other);
        var criteria = new ReaderFeed.Criteria(5, List.of(a, b), "", "");
        var preview = feed.preview(criteria);
        assertThat(feed.sessionCandidates(20)).hasSize(7).doesNotHaveDuplicates();
        assertThat(preview).extracting(ContentItem::getOriginalUrl)
            .containsExactlyElementsOf(IntStream.range(1, 6).mapToObj(i -> batch[6 - i].url()).toList());
        var fixed = preview.stream().map(ContentItem::getId).toList();
        var id = sessions.start(criteria).orElseThrow();
        sessions.act(id, 0, "SKIPPED");
        sessions.act(id, 0, "READ");
        importRows(b, row("new", "new", "Tin mới"));
        rules.replace("", "Cùng sự kiện");
        assertThat(sessions.start(1)).contains(id);
        assertThat(sessions.get(id).entries()).extracting(ReadingSessions.Entry::itemId).containsExactlyElementsOf(fixed);
        assertThat(sessions.get(id).getDone()).isOne();
        sessions.end(id);
        assertThat(sessions.get(id).status()).isEqualTo("ENDED");
        rules.replace("không có kết quả", "");
        assertThat(sessions.start(5)).isEmpty();
    }

    @Test void keepsBothArticlesAndLinksWhenGuidAndUrlDisagree() {
        long source=sourceId();
        var a=row("a","known-a","Alpha");
        var b=row("b","known-b","Beta");
        importer.persist(source,new RssReader.Batch(List.of(a,b),0,2));
        var aId=content.findByRssUrlKey(a.key()).orElseThrow().getId();
        var bId=content.findByRssUrlKey(b.key()).orElseThrow().getId();
        var wrong=row("b","known-a","Không được ghi");
        importer.persist(source,new RssReader.Batch(List.of(wrong),0,1));
        assertThat(content.findById(aId).orElseThrow().getTitle()).isEqualTo("Alpha");
        assertThat(content.findById(bId).orElseThrow().getTitle()).isEqualTo("Beta");
        assertThat(jdbc.sql("select item_id from item_source where source_id=:src order by feed_id")
            .param("src",source).query(Long.class).list()).containsExactly(aId,bId);
        assertThat(sources.findById(source).orElseThrow().getLastMessage()).contains("1 xung đột");
    }

    @Test void conflictingGuidAtAnExistingUrlDoesNotEnrichTheArticleOrRefreshTheSource() {
        long source = sourceId();
        var original = row("same-url", "original-guid", "Bài gốc");
        importRows(source, original);
        var previous = sources.findById(source).orElseThrow().getLastSuccess();
        var conflicting = new RssReader.Item(original.key(), "other-guid", original.url(), "Bài khác",
            "Nội dung khác", "Tác giả khác", Instant.now(), "https://cdn.nhandan.vn/other.jpg");

        assertThat(importer.persist(source, new RssReader.Batch(List.of(conflicting), 0, 1))).isFalse();
        assertThat(content.findByRssUrlKey(original.key()).orElseThrow()).satisfies(article -> {
            assertThat(article.getTitle()).isEqualTo("Bài gốc");
            assertThat(article.getExcerpt()).isNull();
            assertThat(article.getCoverUrl()).isNull();
        });
        var failed = sources.findById(source).orElseThrow();
        assertThat(failed.getLastSuccess()).isEqualTo(previous);
        assertThat(failed.getStatus()).isEqualTo("ERROR");
        assertThat(failed.getLastMessage()).contains("1 xung đột");
    }

    @Test void keepsOneArticleAndReaderStateWhenSharedArticleMovesToANewUrl() {
        var targets = catalog.targets().subList(0, 3);
        targets.forEach(source -> subscriptions.set(source.getId(), true));
        long first = targets.get(0).getId();
        long second = targets.get(1).getId();
        long third = targets.get(2).getId();
        var original = row("original", "a", "Bài chung");
        var moved = row("moved", "a", "Bài chung");

        importRows(first, original);
        importRows(second, row("original", "b", "Bài chung"));
        assertThat(content.count()).isEqualTo(1);
        long itemId = content.findByRssUrlKey(original.key()).orElseThrow().getId();
        long sessionId = sessions.start(5).orElseThrow();
        states.set(itemId, "read", true);
        states.set(itemId, "saved", true);

        importRows(first, moved);
        importRows(third, row("moved", "c", "Bài chung"));
        importRows(first, original);
        importRows(first, moved);

        assertThat(content.count()).isEqualTo(1);
        assertThat(content.findByRssUrlKey(moved.key()).orElseThrow().getId()).isEqualTo(itemId);
        assertThat(content.findByRssUrlKey(original.key()).orElseThrow().getId()).isEqualTo(itemId);
        assertThat(feed.page(0, null, false).getContent()).singleElement().satisfies(article -> {
            assertThat(article.item().getId()).isEqualTo(itemId);
            assertThat(article.item().getOriginalUrl()).isEqualTo(moved.url());
            assertThat(article.sources()).hasSize(3);
            assertThat(article.state()).isEqualTo(new ItemStates.State(true, true));
        });
        assertThat(feed.saved(0).getContent()).singleElement().satisfies(article ->
            assertThat(article.item().getId()).isEqualTo(itemId));
        assertThat(sessions.get(sessionId).getCurrent().itemId()).isEqualTo(itemId);
    }

    @Test void recognizesAnOldUrlAfterAnArticleFromOneSourceMoves() {
        long first = sourceId();
        long second = catalog.targets().get(1).getId();
        var original = row("old", "a", "Bài cũ");
        var moved = row("new", "a", "Bài cũ");

        importRows(first, original);
        importRows(first, moved);
        importRows(second, row("old", "b", "Bài cũ"));

        assertThat(content.count()).isEqualTo(1);
        assertThat(content.findByRssUrlKey(original.key()).orElseThrow().getOriginalUrl()).isEqualTo(moved.url());
        assertThat(content.findByRssUrlKey(moved.key())).isPresent();
        assertThat(jdbc.sql("select count(*) from item_source").query(Long.class).single()).isEqualTo(2);
    }

    @Test void findsOlderArticlesByTitleOrExcerptRegardlessOfFollowsAndRules() {
        long source = sourceId();
        subscriptions.set(source, true);
        rules.replace("", "Tiếng Việt");
        var rows = IntStream.rangeClosed(1, 23).mapToObj(i -> {
            var item = row("archive-" + i, "archive-" + i, i > 20 ? "Tiếng Việt" : "Bài " + i);
            return new RssReader.Item(item.key(), item.feedId(), item.url(), item.title(),
                i <= 20 ? "Lưu trữ tiếng Việt" : null, null, Instant.EPOCH.plusSeconds(i));
        }).toList();
        importer.persist(source, new RssReader.Batch(rows, 0, rows.size()));
        content.flush();
        assertThat(jdbc.sql("update content_item set available=false where identity_key=:key")
            .param("key", rows.getLast().key()).update()).isEqualTo(1);
        subscriptions.set(source, false);

        var first = feed.archive(0, "TIENG VIET");
        assertThat(first.hasNext()).isTrue();
        assertThat(first.map(ReaderFeed.Article::item).map(ContentItem::getOriginalUrl).getContent())
            .containsExactlyElementsOf(rows.reversed().subList(1, 21).stream().map(RssReader.Item::url).toList());
        assertThat(feed.archive(1, "tiếng Việt").map(ReaderFeed.Article::item)
            .map(ContentItem::getOriginalUrl).getContent()).containsExactly(rows.get(1).url(), rows.getFirst().url());
        assertThat(feed.archive(1, "tiếng Việt").hasNext()).isFalse();
        assertThat(feed.archive(0, " ")).isEmpty();
        assertThat(feed.page(0, null, false, "TIENG VIET")).isEmpty();
    }

    @Test void readsOnlyOneBatchWhenItAlreadyHasEnoughFilteredMatches() {
        long source = sourceId();
        subscriptions.set(source, true);
        rules.replace("Java", "");
        var rows = IntStream.range(0, 105)
            .mapToObj(i -> row("batch-" + i, "batch-" + i, "Java " + i))
            .toList();
        importer.persist(source, new RssReader.Batch(rows, 0, rows.size()));

        var page = feed.page(0, source, false);
        assertThat(page.getContent()).hasSize(20);
        assertThat(page.hasNext()).isTrue();
        verify(content).followedSlice(eq(List.of(source)), any(Pageable.class));
    }

    @Test void appliesFilteredOffsetAcrossBatchesAndDetectsTheLastPage() {
        long source = sourceId();
        subscriptions.set(source, true);
        rules.replace("Việt", "khuyến mãi");
        var rows = IntStream.range(0, 125).mapToObj(i -> {
            String title = i <= 20 ? "VIE\u0323\u0302T " + i : i % 2 == 0 ? "ViệtNam" : "Việt khuyến mãi";
            return row("filter-" + i, "filter-" + i, title);
        }).toList();
        importer.persist(source, new RssReader.Batch(rows, 0, rows.size()));

        var first = feed.page(0, source, false);
        assertThat(first.getContent()).extracting(article -> article.item().getTitle())
            .containsExactlyElementsOf(IntStream.rangeClosed(1, 20).mapToObj(i -> "VIE\u0323\u0302T " + (21 - i)).toList());
        assertThat(first.hasNext()).isTrue();
        var last = feed.page(1, source, false);
        assertThat(last.getContent()).extracting(article -> article.item().getTitle()).containsExactly("VIE\u0323\u0302T 0");
        assertThat(last.hasPrevious()).isTrue();
        assertThat(last.hasNext()).isFalse();

        rules.replace("Việt", "khuyến mãi\nViệt 0");
        var exact = feed.page(0, source, false);
        assertThat(exact.getContent()).hasSize(20);
        assertThat(exact.hasNext()).isFalse();
    }

    private void importRows(long source, RssReader.Item... rows) {
        importer.persist(source, new RssReader.Batch(List.of(rows), 0, rows.length));
    }

    private long sourceId() { return catalog.targets().getFirst().getId(); }
    private RssReader.Item row(String path,String guid,String title) {
        var url=URI.create("https://example.org/"+path);
        return new RssReader.Item(RssReader.urlKey(url),guid,url.toString(),title,null,null,Instant.EPOCH);
    }
}
