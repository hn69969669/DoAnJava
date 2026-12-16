package goctin.source;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class SourceController {
    private final CatalogService catalog;
    private final Subscriptions subscriptions;
    private final FeedSync sync;
    private final boolean automaticSync;
    private final long syncPeriodSeconds;

    SourceController(CatalogService catalog, Subscriptions subscriptions, FeedSync sync,
                     Environment environment,
                     @Value("${app.sync.scheduled-enabled:false}") boolean scheduled,
                     @Value("${app.sync.interval-ms:1800000}") long intervalMs) {
        this.catalog = catalog;
        this.subscriptions = subscriptions;
        this.sync = sync;
        this.automaticSync = scheduled && environment.acceptsProfiles(Profiles.of("!demo & !test"));
        this.syncPeriodSeconds = Math.max(1, intervalMs / 1000);
    }

    @GetMapping("/sources")
    String sources(Model model) {
        model.addAttribute("progress", sync.status());
        if (automaticSync) {
            String interval = syncPeriodSeconds % 60 == 0 ? (syncPeriodSeconds / 60) + " phút" : syncPeriodSeconds + " giây";
            model.addAttribute("automaticSyncInterval", interval);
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
}
