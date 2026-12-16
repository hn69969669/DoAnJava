package goctin.video;

import goctin.InvalidInputException;
import goctin.video.youtube.YouTubeApiKey;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class VideoController {
    private static final String KEY_SETTINGS = "redirect:/videos#youtube-credentials";
    private final VideoService videos;
    private final SubscriptionVideoFeed subscriptionVideoFeed;
    private final YouTubeApiKey apiKey;

    VideoController(VideoService videos, SubscriptionVideoFeed subscriptionVideoFeed, YouTubeApiKey apiKey) {
        this.subscriptionVideoFeed = subscriptionVideoFeed;
        this.videos = videos;
        this.apiKey = apiKey;
    }

    @GetMapping("/videos/discover")
    @ResponseBody
    SubscriptionVideoFeed.Result discover() {
        return subscriptionVideoFeed.list();
    }

    @GetMapping("/videos")
    String page(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("personal", subscriptionVideoFeed.enabled());
        model.addAttribute("enabled", videos.configured());
        model.addAttribute("keyEditable", apiKey.editable());
        model.addAttribute("library", videos.library(page));
        model.addAttribute("channels", videos.channels());
        return "video/videos";
    }

    @PostMapping(value = "/videos/api-key", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    String saveApiKey(HttpServletRequest request, RedirectAttributes redirect) {
        String notice;
        if (!apiKey.editable()) {
            notice = "Không thể thay đổi khóa API YouTube tại đây.";
        } else if (request.getQueryString() != null) {
            notice = "Hãy nhập khóa API YouTube qua biểu mẫu.";
        } else {
            String[] submitted = request.getParameterValues("apiKey");
            try {
                if (submitted == null || submitted.length != 1) throw new InvalidInputException();
                apiKey.save(submitted[0]);
                notice = "Đã lưu khóa API YouTube trên máy này. Hãy đồng bộ một kênh để kiểm tra khóa.";
            } catch (InvalidInputException ignored) {
                notice = "Khóa API YouTube không đúng định dạng.";
            } catch (IOException ignored) {
                notice = "Không lưu được khóa API YouTube. Hãy kiểm tra quyền ghi trên máy.";
            }
        }
        redirect.addFlashAttribute("keyNotice", notice);
        return KEY_SETTINGS;
    }

    @PostMapping("/videos/api-key/remove")
    String removeApiKey(RedirectAttributes redirect) {
        String notice;
        if (!apiKey.editable()) {
            notice = "Không thể thay đổi khóa API YouTube tại đây.";
        } else {
            try {
                apiKey.clear();
                notice = "Đã xóa khóa API YouTube khỏi máy này.";
            } catch (IOException ignored) {
                notice = "Không xóa được khóa API YouTube. Hãy kiểm tra quyền ghi trên máy.";
            }
        }
        redirect.addFlashAttribute("keyNotice", notice);
        return KEY_SETTINGS;
    }

    @PostMapping("/videos/sync")
    String sync(@RequestParam(defaultValue="") String channel, RedirectAttributes redirect) throws IOException {
        redirect.addFlashAttribute("notice", videos.sync(channel));
        return "redirect:/videos";
    }

    @PostMapping("/videos/remove")
    String remove(@RequestParam String channel, RedirectAttributes redirect) {
        redirect.addFlashAttribute("notice", videos.remove(channel));
        return "redirect:/videos";
    }
}
