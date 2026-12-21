package vn.goctin.reader;

import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.goctin.source.ArticlePage;
import vn.goctin.source.FeedSync;
import vn.goctin.source.Subscriptions;
import vn.goctin.video.VideoService;
import vn.goctin.InvalidInputException;

@Controller
class ReaderController {
    private static final String ARTICLE_LIST = "reader/feed";

    public record FilterGroup(String type, String label, List<String> phrases) {}

    // One mapping for navigation, paging and returning from state forms.
    private enum ArticleList {
        FEED("feed", "/", "Bản tin"),
        ARCHIVE("archive", "/archive", "Tìm lại bài cũ"),
        SAVED("saved", "/saved", "Đọc sau");

        private final String key;
        private final String path;
        private final String heading;

        ArticleList(String key, String path, String heading) {
            this.key = key;
            this.path = path;
            this.heading = heading;
        }

        static ArticleList fromForm(String key) {
            for (var list : values()) {
                if (list.key.equals(key)) return list;
            }
            return FEED;
        }

        String render(Model model) {
            model.addAttribute("view", key);
            model.addAttribute("listPath", path);
            model.addAttribute("heading", heading);
            return ARTICLE_LIST;
        }
    }

    private final Subscriptions subscriptions;
    private final ReaderFeed feed;
    private final ReaderRules rules;
    private final ItemStates states;

    private final VideoService videos;
    private final vn.goctin.video.VideoChoices choices;
    private final ArticleReader reader;
    private final FeedSync rss;

    ReaderController(VideoService videos, ArticleReader reader, Subscriptions subscriptions, ReaderFeed feed,
                     ReaderRules rules, ItemStates states, FeedSync rss, vn.goctin.video.VideoChoices choices) {
        this.choices = choices;
        this.subscriptions = subscriptions;
        this.videos = videos;
        this.reader = reader;
        this.feed = feed;
        this.rules = rules;
        this.states = states;
        this.rss = rss;
    }

    @GetMapping("/items/{id}/read")
    String read(@PathVariable long id, @RequestParam(defaultValue = "feed") String view,
                @RequestParam(defaultValue = "0") int page, @RequestParam(required = false) Long source,
                @RequestParam(defaultValue = "") String q, @RequestParam(required = false) String layout, Model model) {
        if (q.length() > 120 || page < 0 || page > 10_000) throw new InvalidInputException();
        var target = ArticleList.fromForm(view);
        boolean session = "session".equals(view);
        var article = reader.read(id);
        model.addAttribute("article", article);
        model.addAttribute("item", article.item());
        model.addAttribute("state", states.states(List.of(id)).getOrDefault(id, new ItemStates.State(false, false)));
        model.addAttribute("view", target.key);
        model.addAttribute("listPath", session ? "/sessions" : target.path);
        model.addAttribute("heading", session ? "Phiên đọc" : target.heading);
        model.addAttribute("inSession", session);
        model.addAttribute("selected", target == ArticleList.FEED ? source : null);
        model.addAttribute("pageNumber", page);
        if (!session && target == ArticleList.FEED) model.addAttribute("layoutQuery", ReaderLayout.explicitQuery(layout));
        model.addAttribute("q", q);
        model.addAttribute("hasQuery", !q.isBlank());
        return "reader/article";
    }

    @GetMapping(value = "/items/{id}/reader-fragment", produces = "text/html")
    String readerFragment(@PathVariable long id, Model model) {
        model.addAttribute("article", reader.read(id));
        return "fragments/article :: readerFragment";
    }

    @GetMapping(value = "/items/{id}/body", headers = "X-Reader-Fragment=1")
    String bodyFragment(@PathVariable long id, Model model) {
        model.addAttribute("article", reader.read(id));
        return "fragments/article :: articleBody";
    }

    @GetMapping("/items/{id}/body")
    @ResponseBody
    List<ArticlePage.Block> body(@PathVariable long id) {
        return reader.paragraphs(id);
    }

    @GetMapping("/items/{id}/reader-text")
    @ResponseBody
    ArticleReader.ReaderText readerText(@PathVariable long id) {
        return reader.readerText(id);
    }

    @GetMapping("/")
    String feed(@RequestParam(defaultValue = "0") int page, @RequestParam(required = false) Long source,
                @RequestParam(defaultValue = "") String q, @RequestParam(required = false) String layout,
                Model model, jakarta.servlet.http.HttpServletRequest request) {
        q = q.strip();
        if (q.length() > 120) throw new InvalidInputException();
        model.addAttribute("q", q);
        var mode = ReaderLayout.select(layout);
        var saved = rules.selection();
        model.addAttribute("feedLayout", mode.query());
        model.addAttribute("layoutQuery", ReaderLayout.explicitQuery(layout));
        model.addAttribute("layoutRequested", layout != null);
        model.addAttribute("showFeedArticles", mode.showsArticles());
        model.addAttribute("showFeedVideos", mode.showsVideos());
        model.addAttribute("feedPageNumber", Math.clamp(page, 0, 10_000));
        model.addAttribute("hasSavedFilter", !saved.rules().isEmpty());
        model.addAttribute("topicExamples", TopicSuggestions.examples());
        model.addAttribute("filterScope", saved.scope().name());
        if (mode.showsArticles()) {
            model.addAttribute("page", feed.page(page, source, false, q, saved.rssRules()));
            model.addAttribute("rssProgress", rss.status());
        }
        if (mode.showsVideos()) {
            var youtubeRules = saved.youtubeRules();
            model.addAttribute("interests", rules.text(youtubeRules, "INCLUDE"));
            boolean personal = videos.personal() && vn.goctin.video.VideoOrigin.local(request);
            if (personal) model.addAttribute("clipsPage", choices.page("for-you", "", q, 6, java.util.Set.of()));
            model.addAttribute("personal", personal);
            // Keep manually added channels in the Video library, not in the subscriptions feed.
            var recentVideos = personal ? List.of() : videos.recentVideos(youtubeRules);
            model.addAttribute("videos", recentVideos);
            model.addAttribute("youtubeFilterActive", !youtubeRules.isEmpty());
            model.addAttribute("youtubeFilterEmpty", !personal && !youtubeRules.isEmpty()
                && recentVideos.isEmpty() && videos.hasAvailableVideos());
        }
        model.addAttribute("selected", source);
        model.addAttribute("followedSources", subscriptions.followedTargets());
        return ArticleList.FEED.render(model);
    }

    @GetMapping("/saved")
    String saved(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", feed.saved(page));
        return ArticleList.SAVED.render(model);
    }

    @GetMapping("/archive")
    String archive(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "") String q, Model model) {
        q = q.strip();
        if (q.length() > 120) throw new InvalidInputException();
        model.addAttribute("q", q);
        model.addAttribute("page", feed.archive(page, q));
        return ArticleList.ARCHIVE.render(model);
    }

    @GetMapping("/filters")
    String filters(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="all") String view,
                   @RequestParam(required=false) String[] topics,
                   @RequestParam(defaultValue="include") String destination, Model model) {
        var saved = rules.selection();
        var selection = saved.rules();
        var scope = saved.scope();
        model.addAttribute("filterScope", scope.name());
        model.addAttribute("editScope", model.containsAttribute("draftScope") ? model.getAttribute("draftScope") : scope.name());
        model.addAttribute("hasSavedFilter", !selection.isEmpty());
        var include = filterGroup("INCLUDE", "Muốn xem", selection);
        var exclude = filterGroup("EXCLUDE", "Loại trừ", selection);
        model.addAttribute("activeRules", !selection.isEmpty());
        model.addAttribute("filterGroups", List.of(include, exclude));
        if (model.containsAttribute("draftInclude")) {
            model.addAttribute("include", model.getAttribute("draftInclude"));
            model.addAttribute("exclude", model.getAttribute("draftExclude"));
        } else {
            var draft = TopicSuggestions.apply(String.join("\n", include.phrases()),
                String.join("\n", exclude.phrases()), topics, destination);
            model.addAttribute("include", draft.include());
            model.addAttribute("exclude", draft.exclude());
            model.addAttribute("selectedTopic", draft.topic());
            model.addAttribute("suggestionDestination", destination);
            if (draft.topic() != null) {
                var target = "exclude".equals(destination) ? "Loại trừ" : "Muốn xem";
                model.addAttribute("topicDraftMessage", draft.added() > 0
                    ? "Đã thêm " + draft.added() + " từ khóa vào bản nháp " + target
                        + ". Chưa áp dụng; bấm Lưu và xem thử để lưu."
                    : "Không có từ khóa mới để thêm; bộ lọc đã lưu không thay đổi.");
            }
        }
        boolean excludedOnly = "excluded".equals(view);
        model.addAttribute("previewView", excludedOnly ? "excluded" : "all");
        model.addAttribute("excludedOnly", excludedOnly);
        model.addAttribute("page", excludedOnly
            ? feed.excludedPreview(page, saved.rssRules())
            : feed.page(page, null, true, "", saved.rssRules()));
        return "reader/filters";
    }

    private static FilterGroup filterGroup(String type, String label, List<ReaderRules.Rule> selection) {
        return new FilterGroup(type, label, selection.stream().filter(rule -> rule.type().equals(type))
            .map(ReaderRules.Rule::phrase).toList());
    }

    @PostMapping("/filters")
    String filters(@RequestParam(defaultValue="") String include, @RequestParam(defaultValue="") String exclude,
                   @RequestParam(required=false) String scope, RedirectAttributes redirect) {
        ReaderRules.Scope submitted = null;
        try {
            submitted = ReaderRules.Scope.fromForm(scope);
            rules.replace(include, exclude, submitted);
            if (!exclude.isBlank()) redirect.addAttribute("view", "excluded");
            redirect.addFlashAttribute("filterStatus", include.isBlank() && exclude.isBlank()
                ? "Đã tắt bộ lọc từ khóa." : "Đã lưu và áp dụng bộ lọc từ khóa.");
        } catch (ReaderRules.InvalidRules e) {
            redirect.addFlashAttribute("notice", e.getMessage() + " Bộ lọc trước đó vẫn được giữ.");
            if (include.length() <= ReaderRules.MAX_LIST_LENGTH && exclude.length() <= ReaderRules.MAX_LIST_LENGTH) {
                if (submitted != null) redirect.addFlashAttribute("draftScope", submitted.name());
                redirect.addFlashAttribute("draftInclude", include);
                redirect.addFlashAttribute("draftExclude", exclude);
            }
        }
        return "redirect:/filters";
    }

    @PostMapping("/filters/remove")
    String removeFilter(@RequestParam(defaultValue = "") String type,
                        @RequestParam(defaultValue = "") String phrase, RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("filterStatus", rules.remove(type, phrase)
                ? "Đã bỏ từ khóa khỏi bộ lọc." : "Từ khóa không còn trong bộ lọc.");
        } catch (InvalidInputException ex) {
            redirect.addFlashAttribute("notice", "Từ khóa cần bỏ không hợp lệ. Bộ lọc trước đó vẫn được giữ.");
        }
        return "redirect:/filters";
    }

    @PostMapping("/items/{id}/state")
    String state(@PathVariable long id, @RequestParam String field, @RequestParam boolean value,
                 @RequestParam(defaultValue = "feed") String view, @RequestParam(defaultValue = "0") int page,
                 @RequestParam(required = false) Long source, @RequestParam(defaultValue = "") String q,
                 @RequestParam(required = false) String layout, RedirectAttributes redirect) {
        if (q.length() > 120 || page < 0 || page > 10_000) throw new InvalidInputException();
        states.set(id, field, value);
        var target = ArticleList.fromForm(view);
        if (!q.isBlank()) redirect.addAttribute("q", q);
        if (page > 0) redirect.addAttribute("page", page);
        if (target == ArticleList.FEED && source != null) redirect.addAttribute("source", source);
        var layoutQuery = ReaderLayout.explicitQuery(layout);
        if (target == ArticleList.FEED && layoutQuery != null) redirect.addAttribute("layout", layoutQuery);
        return "redirect:" + target.path;
    }
}
