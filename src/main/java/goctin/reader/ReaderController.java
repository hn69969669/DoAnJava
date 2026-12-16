package goctin.reader;

import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import goctin.source.ArticlePage;
import goctin.source.FeedSync;
import goctin.source.Subscriptions;
import goctin.video.VideoService;
import goctin.InvalidInputException;

@Controller
class ReaderController {
    private static final String ARTICLE_LIST = "reader/feed";

    public record FilterGroup(String type, String label, List<String> phrases) {}

    // One mapping for navigation, paging and returning from state forms.
    private enum ArticleList {
        FEED("feed", "/", "Bản tin"),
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
    private final ArticleReader reader;
    private final FeedSync rss;

    ReaderController(VideoService videos, ArticleReader reader, Subscriptions subscriptions, ReaderFeed feed,
                     ReaderRules rules, ItemStates states, FeedSync rss) {
        this.subscriptions = subscriptions;
        this.videos = videos;
        this.reader = reader;
        this.feed = feed;
        this.rules = rules;
        this.states = states;
        this.rss = rss;
    }

    @GetMapping("/items/{id}/body")
    @ResponseBody
    List<ArticlePage.Block> body(@PathVariable long id) {
        return reader.paragraphs(id);
    }

    @GetMapping("/")
    String feed(@RequestParam(defaultValue = "0") int page, @RequestParam(required = false) Long source,
                @RequestParam(defaultValue = "") String q, Model model) {
        q = q.strip();
        model.addAttribute("q", q);
        model.addAttribute("interests", rules.text(rules.rules(), "INCLUDE"));
        model.addAttribute("page", feed.page(page, source, false, q));
        model.addAttribute("personal", videos.personal());
        model.addAttribute("videos", videos.recentVideos());
        model.addAttribute("selected", source);
        model.addAttribute("followedSources", subscriptions.followedTargets());
        model.addAttribute("rssProgress", rss.status());
        return ArticleList.FEED.render(model);
    }

    @GetMapping("/saved")
    String saved(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", feed.saved(page));
        return ArticleList.SAVED.render(model);
    }

    @GetMapping("/filters")
    String filters(@RequestParam(defaultValue="0") int page, Model model) {
        var selection = rules.rules();
        var include = filterGroup("INCLUDE", "Muốn xem", selection);
        var exclude = filterGroup("EXCLUDE", "Loại trừ", selection);
        model.addAttribute("activeRules", !selection.isEmpty());
        model.addAttribute("filterGroups", List.of(include, exclude));
        model.addAttribute("include", model.containsAttribute("draftInclude")
            ? model.getAttribute("draftInclude") : String.join("\n", include.phrases()));
        model.addAttribute("exclude", model.containsAttribute("draftExclude")
            ? model.getAttribute("draftExclude") : String.join("\n", exclude.phrases()));
        model.addAttribute("page", feed.page(page, null, true));
        return "reader/filters";
    }

    private static FilterGroup filterGroup(String type, String label, List<ReaderRules.Rule> selection) {
        return new FilterGroup(type, label, selection.stream().filter(rule -> rule.type().equals(type))
            .map(ReaderRules.Rule::phrase).toList());
    }

    @PostMapping("/filters")
    String filters(@RequestParam(defaultValue="") String include,@RequestParam(defaultValue="") String exclude,
                   RedirectAttributes redirect) {
        try {
            rules.replace(include, exclude);
            redirect.addFlashAttribute("filterStatus", include.isBlank() && exclude.isBlank()
                ? "Đã tắt bộ lọc từ khóa." : "Đã lưu và áp dụng bộ lọc từ khóa.");
        } catch (ReaderRules.InvalidRules e) {
            redirect.addFlashAttribute("notice", e.getMessage() + " Bộ lọc trước đó vẫn được giữ.");
            if (include.length() <= ReaderRules.MAX_LIST_LENGTH && exclude.length() <= ReaderRules.MAX_LIST_LENGTH) {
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
                 RedirectAttributes redirect) {
        states.set(id, field, value);
        var target = ArticleList.fromForm(view);
        if (!q.isBlank()) redirect.addAttribute("q", q);
        if (page > 0) redirect.addAttribute("page", page);
        if (target == ArticleList.FEED && source != null) redirect.addAttribute("source", source);
        return "redirect:" + target.path;
    }
}
