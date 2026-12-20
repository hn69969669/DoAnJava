package vn.goctin.video;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.goctin.InvalidInputException;

@Controller
@RequestMapping("/videos/choices")
class VideoChoiceController {
    private final VideoChoices choices;
    VideoChoiceController(VideoChoices choices) { this.choices = choices; }

    @GetMapping
    String panel(HttpServletRequest request, Model model,
                 @RequestParam(defaultValue = "for-you") String order, @RequestParam(defaultValue = "") String channel,
                 @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "24") int limit,
                 @RequestHeader(name="X-Opened-Videos", defaultValue="") String opened) {
        if (!VideoOrigin.local(request)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        model.addAttribute("clipsPage", choices.page(order, channel, q, limit, new HashSet<>(Arrays.asList(opened.split(",")))));
        model.addAttribute("personal", true);
        return "fragments/video :: discoveryPanel";
    }

    @PostMapping
    String change(HttpServletRequest request, RedirectAttributes redirect, @RequestParam String ticket,
                  @RequestParam String video, @RequestParam String action,
                  @RequestParam(defaultValue="for-you") String order, @RequestParam(defaultValue="") String channel,
                  @RequestParam(defaultValue="") String q, @RequestParam(defaultValue="24") int limit) {
        VideoOrigin.requireForm(request);
        if (!Set.of("for-you","new","later","hidden").contains(order) || q.length() > 120
                || channel.length() > 24 || limit < 1 || limit > 5000) throw new InvalidInputException();
        choices.change(ticket, video, action);
        redirect.addAttribute("order", order).addAttribute("channel", channel).addAttribute("q", q)
            .addAttribute("limit", limit);
        return "redirect:/videos#discover";
    }

    @PostMapping("/preview")
    String preview(HttpServletRequest request, Model model, @RequestParam String ticket,
                   @RequestParam(defaultValue="") List<String> later,
                   @RequestParam(defaultValue="") List<String> hidden) {
        VideoOrigin.requireForm(request);
        model.addAttribute("preview", choices.preview(ticket, later, hidden));
        return "video/import";
    }

    @PostMapping("/import")
    String restore(HttpServletRequest request, RedirectAttributes redirect, @RequestParam String ticket,
                   @RequestParam boolean confirmed, @RequestParam List<String> selected) {
        VideoOrigin.requireForm(request);
        if (!confirmed || selected.isEmpty() || selected.size() > 1000) throw new InvalidInputException();
        var later = new ArrayList<String>();
        var hidden = new ArrayList<String>();
        for (var value : selected) {
            if (!value.matches("[LBH][a-zA-Z0-9_-]{11}")) throw new InvalidInputException();
            if (!value.startsWith("H")) later.add(value.substring(1));
            if (!value.startsWith("L")) hidden.add(value.substring(1));
        }
        var result = choices.restore(ticket, later, hidden);
        redirect.addFlashAttribute("choiceNotice", "Đã nhập " + result.rows().size()
            + " video. Không đối chiếu được " + result.unknown() + ". Giữ nguyên " + result.existing() + " lựa chọn đã có.");
        return "redirect:/videos#discover";
    }

    @ExceptionHandler(VideoChoices.StaleConnection.class)
    String stale(RedirectAttributes redirect) {
        redirect.addFlashAttribute("choiceNotice", "Kết nối đã thay đổi hoặc video không còn khả dụng. Chưa ghi dữ liệu. Hãy kiểm tra lại tài khoản.");
        return "redirect:/videos#youtube-personal";
    }
}
