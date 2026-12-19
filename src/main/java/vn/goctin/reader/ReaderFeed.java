package vn.goctin.reader;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.goctin.content.*;
import vn.goctin.source.*;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class ReaderFeed {
    private static final int PAGE_SIZE = 20;
    private static final int INITIAL_BATCH = 32;
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");
    private final ContentRepository content;
    private final ItemSourceRepository links;
    private final CatalogService catalog;
    private final ReaderRules rules;
    private final ItemStates states;
    private final Subscriptions subscriptions;

    ReaderFeed(ContentRepository content, ItemSourceRepository links, CatalogService catalog, ReaderRules rules,
               ItemStates states, Subscriptions subscriptions) {
        this.content = content; this.links = links; this.catalog = catalog; this.rules = rules; this.states = states;
        this.subscriptions = subscriptions;
    }

    public record Article(ContentItem item, List<String> sources, ReaderRules.Decision decision, ItemStates.State state) {}

    @Transactional(readOnly = true)
    public Slice<Article> page(int requested, Long source, boolean preview) {
        return page(requested, source, preview, "");
    }

    public static String fold(String text) {
        var normalized = java.text.Normalizer.normalize(text.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(normalized).replaceAll("").replace('đ', 'd').strip();
    }

    @Transactional(readOnly = true)
    public Slice<Article> page(int requested, Long source, boolean preview, String query) {
        return page(requested, source, preview, query, rules.rssRules());
    }

    @Transactional(readOnly = true)
    public Slice<Article> page(int requested, Long source, boolean preview, String query,
                               List<ReaderRules.Rule> selection) {
        var term = fold(query);
        var all = catalogIds(source);
        var pageable = PageRequest.of(Math.clamp(requested, 0, 10_000), PAGE_SIZE);
        if (all.isEmpty()) return new SliceImpl<>(List.of(), pageable, false);
        if (preview || (selection.isEmpty() && term.isEmpty())) {
            var batch = slice(all, pageable);
            return new SliceImpl<>(decorate(batch.getContent(), selection), pageable, batch.hasNext());
        }
        if (pageable.getOffset() == 0) {
            var head = slice(all, PageRequest.of(0, INITIAL_BATCH));
            var visible = head.stream().filter(item -> matches(item.getTitle(), item.getExcerpt(),
                    item.getPublisher(), selection, term)).limit(PAGE_SIZE + 1).toList();
            if (visible.size() > PAGE_SIZE || !head.hasNext()) {
                return articleSlice(visible, pageable, selection, visible.size() > PAGE_SIZE);
            }
        }

        var ids = matchingIds(all, selection, term, false, pageable.getOffset(), PAGE_SIZE + 1);
        return loadPage(ids, pageable, selection);
    }

    @Transactional(readOnly = true)
    public Slice<Article> excludedPreview(int requested, List<ReaderRules.Rule> selection) {
        var pageable = PageRequest.of(Math.clamp(requested, 0, 10_000), PAGE_SIZE);
        var sources = catalogIds(null);
        if (sources.isEmpty() || selection.stream().noneMatch(rule -> "EXCLUDE".equals(rule.type()))) {
            return new SliceImpl<>(List.of(), pageable, false);
        }
        List<Long> ids;
        try (var rows = sources.size() == 1 ? content.sourceCandidates(sources.iterator().next())
                : content.candidates(ReaderProfile.LOCAL_ID, sources, false)) {
            ids = rows.filter(row -> ReaderRules.decide(row.title(), row.excerpt(), selection).excluded())
                .skip(pageable.getOffset()).limit(PAGE_SIZE + 1L).map(ContentRepository.Candidate::id).toList();
        }
        return loadPage(ids, pageable, selection);
    }

    @Transactional(readOnly = true)
    public Slice<Article> archive(int requested, String query) {
        var pageable = PageRequest.of(Math.clamp(requested, 0, 10_000), PAGE_SIZE);
        var term = fold(query);
        if (term.isEmpty()) return new SliceImpl<>(List.of(), pageable, false);
        List<Long> ids;
        try (var rows = content.archiveCandidates()) {
            ids = rows.filter(row -> fold(Objects.toString(row.title(), "")).contains(term)
                    || fold(Objects.toString(row.excerpt(), "")).contains(term))
                .skip(pageable.getOffset()).limit(PAGE_SIZE + 1).map(ContentRepository.Candidate::id).toList();
        }
        return loadPage(ids, pageable, List.of());
    }

    private Slice<Article> loadPage(List<Long> ids, Pageable pageable, List<ReaderRules.Rule> selection) {
        var pageIds = ids.stream().limit(PAGE_SIZE).toList();
        var byId = new HashMap<Long, ContentItem>();
        content.findAllById(pageIds).forEach(item -> byId.put(item.getId(), item));
        var items = pageIds.stream().map(byId::get).filter(Objects::nonNull).toList();
        return articleSlice(items, pageable, selection, ids.size() > PAGE_SIZE);
    }

    private Slice<Article> articleSlice(List<ContentItem> items, Pageable pageable,
                                        List<ReaderRules.Rule> selection, boolean next) {
        return new SliceImpl<>(decorate(items.stream().limit(PAGE_SIZE).toList(), selection), pageable, next);
    }

    private Slice<ContentItem> slice(Collection<Long> sources, Pageable pageable) {
        return sources.size() == 1 ? content.followedSlice(sources, pageable)
                : content.multiFeedSlice(sources, pageable);
    }

    private boolean matches(String title, String excerpt, String publisher,
                            List<ReaderRules.Rule> selection, String term) {
        return (selection.isEmpty() || ReaderRules.decide(title, excerpt, selection).show())
                && (term.isEmpty() || fold(String.join(" ", Objects.toString(title, ""),
                    Objects.toString(excerpt, ""), publisher)).contains(term));
    }

    private List<Long> matchingIds(Collection<Long> sources, List<ReaderRules.Rule> selection, String term,
                                   boolean unreadOnly, long skip, int limit) {
        if (sources.isEmpty()) return List.of();
        try (var rows = !unreadOnly && sources.size() == 1 ? content.sourceCandidates(sources.iterator().next())
                : content.candidates(ReaderProfile.LOCAL_ID, sources, unreadOnly)) {
            return rows.filter(row -> matches(row.title(), row.excerpt(), row.publisher(), selection, term))
                    .skip(skip).limit(limit).map(ContentRepository.Candidate::id).toList();
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    public Page<Article> saved(int requested) {
        var page = content.saved(PageRequest.of(Math.clamp(requested, 0, 10_000), PAGE_SIZE));
        int lastPage = Math.max(0, page.getTotalPages() - 1);
        if (page.getNumber() > lastPage) {
            var last = page.getPageable().withPage(lastPage);
            // Removing the last saved item on a page can invalidate its URL.
            page = page.getTotalElements() == 0 ? Page.empty(last) : content.saved(last);
        }
        return decoratePage(page, rules.rssRules());
    }

    @Transactional(readOnly = true)
    public List<Long> sessionCandidates(int limit) {
        return matchingIds(catalogIds(null), rules.rssRules(), "", true, 0, limit);
    }

    public record Criteria(int size, List<Long> sources, String include, String exclude) {
        public Criteria {
            if (size < 1 || size > 20) throw new vn.goctin.InvalidInputException();
            sources = List.copyOf(sources);
        }
    }

    @Transactional(readOnly = true)
    public List<Long> sessionCandidates(Criteria criteria) {
        var allowed = catalogIds(null);
        if (!allowed.containsAll(criteria.sources())) return List.of();
        var selection = rules.temporary(criteria.include(), criteria.exclude());
        return matchingIds(criteria.sources(), selection, "", true, 0, criteria.size());
    }

    @Transactional(readOnly = true)
    public List<ContentItem> preview(Criteria criteria) {
        var ids = sessionCandidates(criteria);
        var items = new HashMap<Long, ContentItem>();
        content.findAllById(ids).forEach(item -> items.put(item.getId(), item));
        return ids.stream().map(items::get).filter(Objects::nonNull).toList();
    }

    private Collection<Long> catalogIds(Long source) {
        if (source != null) {
            long id = catalog.target(source).getId();
            return subscriptions.followed().contains(id) ? List.of(id) : List.of();
        }
        return subscriptions.followedTargets().stream().map(SourceTarget::getId).toList();
    }

    private Page<Article> decoratePage(Page<ContentItem> page, List<ReaderRules.Rule> selection) {
        var decorated = decorate(page.getContent(), selection);
        return new PageImpl<>(decorated, page.getPageable(), page.getTotalElements());
    }

    private List<Article> decorate(List<ContentItem> items, List<ReaderRules.Rule> selection) {
        if (items.isEmpty()) return List.of();
        var ids = items.stream().map(ContentItem::getId).toList();
        var map = states.states(ids);
        var names = new HashMap<Long, List<String>>();
        for (var link : links.withSources(ids)) {
            var source = link.getSource();
            names.computeIfAbsent(link.getItem().getId(), ignored -> new ArrayList<>())
                .add(source.getPublisher() + " · " + source.getLabel());
        }
        return items.stream().map(item -> new Article(item, List.copyOf(names.getOrDefault(item.getId(), List.of())),
            ReaderRules.decide(item, selection), map.getOrDefault(item.getId(), new ItemStates.State(false, false)))).toList();
    }
}
