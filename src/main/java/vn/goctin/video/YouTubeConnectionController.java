package vn.goctin.video;

import vn.goctin.video.youtube.YouTubeOAuth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Connect only from the same loopback origin that receives Google's desktop callback. */
@Controller
@RequestMapping("/videos/oauth")
class YouTubeConnectionController {
    private static final String VIDEO_PAGE = "redirect:/videos#youtube-personal";
    private static final String EXPIRED = "Phiên kết nối không hợp lệ hoặc đã hết hạn. Mở lại trang Video rồi thử lại.";
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");
    private final YouTubeOAuth oauth;
    private final SubscriptionVideoFeed feed;

    YouTubeConnectionController(YouTubeOAuth oauth, SubscriptionVideoFeed feed) {
        this.oauth = oauth;
        this.feed = feed;
    }

    static boolean local(HttpServletRequest request) {
        int port = request.getLocalPort();
        String host = request.getHeader("Host");
        return port > 0 && port <= 65535 && "http".equals(request.getScheme())
            && request.getContextPath().isEmpty()
            && (("127.0.0.1:" + port).equals(host) || (port == 80 && "127.0.0.1".equals(host)))
            && LOOPBACK.contains(request.getRemoteAddr()) && LOOPBACK.contains(request.getLocalAddr());
    }

    // Every mutation except the provider callback is a Spring Security CSRF-protected form POST.
    private static void requireForm(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (!local(request) || request.getQueryString() != null
                || (origin != null && !origin.equals("http://" + request.getHeader("Host")))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    @PostMapping(value = "/start", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    String start(MultipartHttpServletRequest request, HttpServletResponse response,
            RedirectAttributes redirect) throws IOException {
        requireForm(request);
        if (!oauth.editable()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var files = request.getFiles("desktopClient");
        if (files.size() > 1 || (!files.isEmpty() && files.getFirst().getSize() > 16 * 1024)) {
            return notice(redirect, "Chỉ chọn một tệp JSON OAuth loại Desktop app, tối đa 16 KiB.");
        }
        String client = "";
        if (!files.isEmpty() && !files.getFirst().isEmpty()) {
            try {
                client = new String(files.getFirst().getBytes(), StandardCharsets.UTF_8);
            } catch (IOException ignored) {
                return notice(redirect, "Không đọc được tệp kết nối. Hãy chọn lại tệp JSON OAuth.");
            }
        } else if (!oauth.hasClient()) {
            return notice(redirect, "Chọn tệp JSON OAuth loại Desktop app trước khi kết nối với Google.");
        }
        try {
            var url = oauth.begin(client, request.getSession().getId(), request.getLocalPort());
            response.setHeader("Referrer-Policy", "no-referrer");
            response.sendRedirect(url.toASCIIString());
            return null;
        } catch (YouTubeOAuth.Failure failure) {
            return notice(redirect, failure.getMessage());
        }
    }

    @GetMapping("/callback")
    String callback(HttpServletRequest request, HttpServletResponse response, RedirectAttributes redirect) {
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Cache-Control", "no-store");
        if (!local(request) || !oauth.editable()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var session = request.getSession(false);
        var state = single(request, "state");
        if (session == null || state == null) return notice(redirect, EXPIRED);

        String code = single(request, "code");
        if (request.getParameterValues("error") != null || code == null) {
            oauth.cancel(state, session.getId());
            return notice(redirect, "Chưa kết nối. Google không cấp quyền hoặc bạn đã hủy. Bạn có thể thử lại.");
        }
        try {
            oauth.complete(state, code, session.getId(), request.getLocalPort());
            feed.connectionChanged();
            redirect.addFlashAttribute("oauthChanged", true);
            return notice(redirect, "Đã kết nối với Google. Xem tiến độ tải kênh trong mục Dành cho bạn.");
        } catch (YouTubeOAuth.Failure failure) {
            return notice(redirect, failure.getMessage());
        }
    }

    @PostMapping("/legacy")
    String useSavedConnection(HttpServletRequest request, RedirectAttributes redirect) {
        requireForm(request);
        if (!oauth.editable() || oauth.configured() || !oauth.legacyAvailable()) {
            return notice(redirect, "Không có kết nối cũ khả dụng để nhập.");
        }
        try {
            oauth.useLegacy();
            feed.connectionChanged();
            redirect.addFlashAttribute("oauthChanged", true);
            return notice(redirect, "Đã nhập kết nối cũ. Kiểm tra kết quả xác thực trong mục Dành cho bạn.");
        } catch (YouTubeOAuth.Failure failure) {
            return notice(redirect, failure.getMessage());
        }
    }

    @PostMapping("/refresh")
    String refresh(HttpServletRequest request, RedirectAttributes redirect) {
        requireForm(request);
        if (!feed.enabled()) return notice(redirect, "Kết nối với Google để cập nhật các kênh đã đăng ký.");
        feed.requestRefresh();
        return notice(redirect, "Xem kết quả trong Dành cho bạn. Các lần bấm gần nhau có thể được gộp trong 30 giây hoặc chờ giới hạn của Google.");
    }

    @PostMapping("/disconnect")
    String disconnect(HttpServletRequest request, RedirectAttributes redirect) {
        requireForm(request);
        if (!oauth.editable()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        try {
            oauth.disconnect();
            feed.connectionChanged();
            redirect.addFlashAttribute("oauthChanged", true);
            return notice(redirect, "Đã ngắt kết nối tại Góc Tin. Quyền trên Google và hồ sơ cũ không thay đổi.");
        } catch (YouTubeOAuth.Failure failure) {
            return notice(redirect, failure.getMessage());
        }
    }

    private static String single(HttpServletRequest request, String field) {
        var values = request.getParameterValues(field);
        return values == null || values.length != 1 || values[0].isBlank() ? null : values[0];
    }

    private static String notice(RedirectAttributes redirect, String message) {
        redirect.addFlashAttribute("oauthNotice", message);
        return VIDEO_PAGE;
    }
}
