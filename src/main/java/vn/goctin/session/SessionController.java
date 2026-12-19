package vn.goctin.session;

import java.util.List;
import vn.goctin.reader.ReaderFeed;
import vn.goctin.reader.ReaderRules;
import vn.goctin.source.Subscriptions;
import vn.goctin.source.SourceTarget;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class SessionController {
    private final ReadingSessions sessions;

    private final ReaderFeed feed;
    private final ReaderRules rules;
    private final Subscriptions subscriptions;

    SessionController(ReadingSessions sessions, ReaderFeed feed, ReaderRules rules, Subscriptions subscriptions) {
        this.sessions = sessions;
        this.feed = feed;
        this.rules = rules;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/sessions")
    String sessions(@RequestParam(required=false) Long source, Model model) {
        var active = sessions.active();
        if (active.isPresent()) return "redirect:/sessions/" + active.get();
        var targets = subscriptions.followedTargets();
        if (!model.containsAttribute("criteria")) {
            var selection = rules.rssRules();
            var ids = targets.stream().map(SourceTarget::getId).filter(id -> source == null || source.equals(id)).toList();
            model.addAttribute("criteria", new ReaderFeed.Criteria(5, ids, rules.text(selection,"INCLUDE"),
                    rules.text(selection,"EXCLUDE")));
        }
        return form((ReaderFeed.Criteria) model.getAttribute("criteria"), model);
    }

    private String form(ReaderFeed.Criteria criteria, Model model) {
        model.addAttribute("criteria", criteria);
        model.addAttribute("include", criteria.include());
        model.addAttribute("exclude", criteria.exclude());
        model.addAttribute("targets", subscriptions.followedTargets());
        return "session/session";
    }

    @GetMapping("/sessions/{id}")
    String session(@PathVariable long id,Model model) {
        model.addAttribute("sessionView",sessions.get(id));
        return "session/session";
    }
    @PostMapping("/sessions")
    String start(@RequestParam int size, @RequestParam(required=false) List<Long> sources,
                 @RequestParam(required=false) String include, @RequestParam(required=false) String exclude,
                 @RequestParam(defaultValue="false") boolean preview, Model model, RedirectAttributes redirect) {
        boolean legacy = include == null && exclude == null && sources == null;
        var criteria = new ReaderFeed.Criteria(size, sources == null ? List.of() : sources,
                include == null ? "" : include, exclude == null ? "" : exclude);
        var active = sessions.active();
        if (active.isPresent()) return "redirect:/sessions/" + active.get();
        try {
            if (preview) {
                model.addAttribute("matches", feed.preview(criteria));
                return form(criteria, model);
            }
            var id = legacy ? sessions.start(size) : sessions.start(criteria);
            if (id.isPresent()) {
                int count = sessions.get(id.get()).entries().size();
                if (count < size) redirect.addFlashAttribute("notice", "Có " + count + " bài phù hợp trong phiên này.");
                return "redirect:/sessions/" + id.get();
            }
            redirect.addFlashAttribute("notice","Chưa có bài chưa đọc phù hợp. Hãy kiểm tra nguồn và bộ lọc.");
        } catch (ReaderRules.InvalidRules e) {
            redirect.addFlashAttribute("notice", e.getMessage());
        }
        if (!legacy) redirect.addFlashAttribute("criteria", criteria);
        return "redirect:/sessions";
    }
    @PostMapping("/sessions/{id}/action")
    String action(@PathVariable long id,@RequestParam int position,@RequestParam String action) {
        sessions.act(id,position,action);
        return "redirect:/sessions/" + id;
    }
    @PostMapping("/sessions/{id}/end")
    String end(@PathVariable long id) {
        sessions.end(id);
        return "redirect:/sessions/" + id;
    }
}
