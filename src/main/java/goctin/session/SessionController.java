package goctin.session;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class SessionController {
    private final ReadingSessions sessions;

    SessionController(ReadingSessions sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/sessions")
    String sessions() { return sessions.active().map(id -> "redirect:/sessions/" + id).orElse("session/session"); }
    @GetMapping("/sessions/{id}")
    String session(@PathVariable long id,Model model) {
        model.addAttribute("sessionView",sessions.get(id));
        return "session/session";
    }
    @PostMapping("/sessions")
    String start(@RequestParam int size,RedirectAttributes redirect) {
        var id=sessions.start(size);
        if (id.isPresent()) return "redirect:/sessions/" + id.get();
        redirect.addFlashAttribute("notice","Chưa có bài chưa đọc phù hợp. Hãy kiểm tra nguồn và bộ lọc.");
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
