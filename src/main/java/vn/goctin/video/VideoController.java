package vn.goctin.video;

import vn.goctin.video.youtube.YouTubeApiKey;
import vn.goctin.video.youtube.YouTubeOAuth;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

@Controller
class VideoController {
    private final VideoService videos;
    private final VideoChoices choices;
    private final YouTubeApiKey apiKey;
    private final YouTubeOAuth oauth;

    VideoController(VideoService videos, YouTubeApiKey apiKey, YouTubeOAuth oauth, VideoChoices choices) {
        this.choices = choices;
        this.oauth = oauth;
        this.videos = videos;
        this.apiKey = apiKey;
    }

    @GetMapping("/videos/discover")
    @ResponseBody
    SubscriptionVideoFeed.Result discover(HttpServletRequest request) {
        if (!VideoOrigin.local(request)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return videos.discover();
    }

    @GetMapping("/videos")
    String page(@RequestParam(defaultValue = "0") int page, HttpServletRequest request, Model model,
                @RequestParam(defaultValue = "for-you") String order,
                @RequestParam(defaultValue = "") String channel, @RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "24") int limit) {
        boolean local = VideoOrigin.local(request);
        boolean personal = local && videos.personal();
        boolean editable = local && oauth.editable();
        model.addAttribute("personal", personal);
        model.addAttribute("q", q);
        if (personal) model.addAttribute("clipsPage", choices.page(order, channel, q, limit, java.util.Set.of()));
        model.addAttribute("oauthLocal", local);
        model.addAttribute("oauthLoopback", "http://127.0.0.1:" + request.getLocalPort() + "/videos#youtube-personal");
        model.addAttribute("oauthEditable", editable);
        model.addAttribute("oauthHasClient", editable && oauth.hasClient());
        model.addAttribute("oauthPersistent", editable && oauth.persistent());
        model.addAttribute("oauthLegacy", editable && !personal && oauth.legacyAvailable());
        boolean libraryEnabled = videos.libraryEnabled();
        model.addAttribute("libraryEnabled", libraryEnabled);
        if (!libraryEnabled) return "video/videos";
        model.addAttribute("manualPage", request.getParameter("page") != null);
        model.addAttribute("enabled", videos.configured());
        model.addAttribute("keyEditable", apiKey.editable());
        var library = videos.library(page);
        model.addAttribute("library", library.page());
        model.addAttribute("youtubeFilterActive", library.filtered());
        model.addAttribute("hiddenVideos", library.hidden());
        model.addAttribute("channels", videos.channels());
        return "video/videos";
    }

}
