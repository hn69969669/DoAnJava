package vn.goctin.video;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class VideoOrigin {
    private VideoOrigin() {}
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");
    public static boolean local(HttpServletRequest request) {
        int port = request.getLocalPort();
        String host = request.getHeader("Host");
        return port > 0 && port <= 65535 && "http".equals(request.getScheme())
            && request.getContextPath().isEmpty()
            && (("127.0.0.1:" + port).equals(host) || (port == 80 && "127.0.0.1".equals(host)))
            && LOOPBACK.contains(request.getRemoteAddr()) && LOOPBACK.contains(request.getLocalAddr());
    }

    // Every mutation except the provider callback is a Spring Security CSRF-protected form POST.
    static void requireForm(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (!local(request) || request.getQueryString() != null
                || (origin != null && !origin.equals("http://" + request.getHeader("Host")))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

}
