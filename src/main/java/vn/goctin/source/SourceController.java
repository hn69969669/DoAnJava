package vn.goctin.source;

import java.io.IOException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class SourceController {
    private final CatalogService catalog;
    private final Subscriptions subscriptions;
    private final FeedSync sync;
    private final RssRefreshSettings refreshSettings;

    SourceController(CatalogService catalog, Subscriptions subscriptions, FeedSync sync,
                     RssRefreshSettings refreshSettings) {
        this.catalog = catalog;
        this.subscriptions = subscriptions;
        this.sync = sync;
        this.refreshSettings = refreshSettings;
    }

    @GetMapping("/sources")
    String sources(Model model) {
        model.addAttribute("progress", sync.status());
        if (refreshSettings.enabled()) {
            model.addAttribute("refreshMinutes", refreshSettings.selectedMinutes());
            model.addAttribute("refreshOptions", RssRefreshSettings.CHOICES);
            model.addAttribute("refreshLabel", refreshSettings.label());
        }
        model.addAttribute("sources", catalog.targets());
        model.addAttribute("followed", subscriptions.followed());
        return "source/sources";
    }
    @GetMapping("/sources/progress")
    @ResponseBody
    FeedSync.Status progress() { return sync.status(); }
    @PostMapping("/sources/{id}/follow")
    String follow(@PathVariable long id,@RequestParam boolean following) {
        subscriptions.set(id,following);
        return "redirect:/sources";
    }
    @PostMapping("/sources/start")
    String start(@RequestParam(defaultValue = "false") boolean background, RedirectAttributes redirect) {
        String notice = background ? sync.startAll() : sync.followAllAndSync();
        if (!notice.isEmpty()) redirect.addFlashAttribute("notice", notice);
        return background ? "redirect:/sources" : "redirect:/";
    }

    @PostMapping("/sources/sync")
    String sync(@RequestParam(required=false) Long id, @RequestParam(defaultValue = "false") boolean background,
                RedirectAttributes redirect) {
        String notice = background ? sync.start(id) : sync.sync(id);
        if (!notice.isEmpty()) redirect.addFlashAttribute("notice", notice);
        return "redirect:/sources";
    }

    @PostMapping("/sources/refresh-home")
    String refreshHome(@RequestParam(required = false) Long source, @RequestParam(defaultValue = "") String q,
                       @RequestParam(required = false) String layout, RedirectAttributes redirect) {
        String notice = sync.start(null);
        if (!notice.isEmpty()) redirect.addFlashAttribute("notice", notice);
        if (source != null && subscriptions.followed().contains(source)) redirect.addAttribute("source", source);
        q = q.strip();
        if (!q.isEmpty() && q.length() <= 120) redirect.addAttribute("q", q);
        var layoutQuery = vn.goctin.reader.ReaderLayout.explicitQuery(layout);
        if (layoutQuery != null) redirect.addAttribute("layout", layoutQuery);
        return "redirect:/";
    }

    @PostMapping("/sources/auto-refresh")
    String autoRefresh(@RequestParam int minutes, RedirectAttributes redirect) {
        try {
            refreshSettings.select(minutes);
            redirect.addFlashAttribute("notice", minutes == 0 ? "Đã tắt đồng bộ RSS tự động."
                : "Đã lưu chu kỳ đồng bộ RSS: " + minutes + " phút.");
        } catch (IOException e) {
            redirect.addFlashAttribute("notice", "Không lưu được chu kỳ RSS. Cài đặt trước vẫn được giữ.");
        }
        return "redirect:/sources#rss-auto";
    }
}
