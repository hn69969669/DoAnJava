package vn.goctin.video;

import vn.goctin.InvalidInputException;
import vn.goctin.video.youtube.YouTubeApiKey;
import org.springframework.context.annotation.Profile;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@Profile({"demo", "m4"})
class PublicVideoController {
    private static final String KEY_SETTINGS = "redirect:/videos#youtube-credentials";
    private final VideoService videos;
    private final YouTubeApiKey apiKey;

    PublicVideoController(VideoService videos, YouTubeApiKey apiKey) {
        this.videos = videos;
        this.apiKey = apiKey;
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
                notice = "Đã lưu khóa API cho kênh công khai. Khóa này không cho biết bạn đã đăng ký kênh nào.";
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
