package goctin.video.youtube;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;

@Service
public class YouTubeOAuth {
    public static final String READ_ONLY = "https://www.googleapis.com/auth/youtube.readonly";
    private static final URI TOKEN_URL = URI.create("https://oauth2.googleapis.com/token");
    private static final URI REVOKE_URL = URI.create("https://oauth2.googleapis.com/revoke");
    private static final String SUBSCRIPTIONS = "https://www.googleapis.com/youtube/v3/subscriptions"
            + "?part=snippet&mine=true&order=alphabetical&maxResults=50"
            + "&fields=" + encode("nextPageToken,pageInfo(totalResults),items(snippet(resourceId(channelId)))");
    private static final int MAX_PAGES = 20;
    private final ObjectMapper json;
    private final boolean enabled;
    private final String clientId;
    private final String clientSecret;
    private final String refreshToken;
    private final Transport transport;

    @Autowired
    YouTubeOAuth(ObjectMapper json, Environment env) {
        this(json, !env.acceptsProfiles(Profiles.of("demo"))
                && Boolean.TRUE.equals(env.getProperty("GOCTIN_YOUTUBE_SYNC_ENABLED", Boolean.class, false))
                && List.of("127.0.0.1", "::1", "localhost").contains(env.getProperty("server.address", "")),
            env.getProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_ID"),
            env.getProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_SECRET"),
            env.getProperty("GOCTIN_YOUTUBE_OAUTH_REFRESH_TOKEN"), new YouTubeHttpTransport("Authorization")::send);
    }

    YouTubeOAuth(ObjectMapper json, boolean enabled, String clientId, String clientSecret, String refreshToken, Transport transport) {
        this.json = json;
        this.enabled = enabled;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.refreshToken = refreshToken;
        this.transport = transport;
    }

    public boolean configured() {
        return enabled && present(clientId) && present(clientSecret) && present(refreshToken);
    }

    public String accessToken() throws Failure {
        if (!configured()) throw new Failure("Chưa kết nối YouTube cá nhân.", false, null);
        var response = send(post(TOKEN_URL, "grant_type=refresh_token&client_id=" + encode(clientId)
                + "&client_secret=" + encode(clientSecret) + "&refresh_token=" + encode(refreshToken)));
        if (response.status() != 200) {
            if (response.status() == 400 && "invalid_grant".equals(string(body(response), "error"))) {
                throw new Failure("Kết nối YouTube đã hết hạn hoặc bị thu hồi. Cần cấp quyền lại.", true, null);
            }
            throw failed(response, "Google không làm mới được quyền đọc YouTube.");
        }
        var body = body(response);
        var token = string(body, "access_token");
        var scope = string(body, "scope");
        if (!present(token) || !token.matches("[A-Za-z0-9._~+/-]{1,4096}={0,2}")
                || !"Bearer".equalsIgnoreCase(string(body, "token_type"))
                || (scope != null && !READ_ONLY.equals(scope.strip()))) {
            throw new Failure("Google không trả thông tin cấp quyền chỉ đọc hợp lệ.", false, null);
        }
        return token;
    }

    public List<String> subscriptions(String accessToken) throws Failure {
        return subscriptions(accessToken, () -> false);
    }

    public List<String> subscriptions(String accessToken, java.util.function.BooleanSupplier cancelled) throws Failure {
        var ids = new LinkedHashSet<String>();
        var tokens = new HashSet<String>();
        String next = "";
        for (int i = 0; i < MAX_PAGES; i++) {
            if (cancelled.getAsBoolean()) throw new Failure("Đồng bộ YouTube đã tạm dừng.", false, null);
            var request = HttpRequest.newBuilder(URI.create(SUBSCRIPTIONS + next))
                    .timeout(Duration.ofSeconds(8)).header("Accept", "application/json")
                    .header("Authorization", "Bearer " + accessToken).GET().build();
            var response = send(request);
            if (response.status() != 200) {
                throw failed(response, "YouTube không cho đọc danh sách kênh đăng ký.");
            }
            var page = body(response);
            var items = page.path("items");
            if (!items.isArray() || items.size() > 50) throw invalidList();
            for (var row : items) {
                String id = string(row.path("snippet").path("resourceId"), "channelId");
                if (!YouTubeClient.validChannelId(id) || !ids.add(id)) throw invalidList();
            }
            var token = page.get("nextPageToken");
            if (token == null || token.isNull()) {
                var total = page.path("pageInfo").path("totalResults");
                // An omitted or truncated total is not proof that missing channels were unsubscribed.
                if (ids.size() == MAX_PAGES * 50 || !total.isIntegralNumber()
                        || !total.canConvertToInt() || total.asInt() != ids.size()) {
                    throw invalidList();
                }
                return List.copyOf(ids);
            }
            if (!token.isString() || !present(token.asString()) || token.asString().length() > 1024
                    || !tokens.add(token.asString())) throw invalidList();
            next = "&pageToken=" + encode(token.asString());
        }
        // Do not reconcile from an incomplete snapshot, including a provider pagination limit.
        throw invalidList();
    }

    public void revoke() throws Failure {
        if (!configured()) throw new Failure("Chưa kết nối YouTube cá nhân.", false, null);
        var response = send(post(REVOKE_URL, "token=" + encode(refreshToken)));
        if (response.status() != 200
                && !(response.status() == 400 && "invalid_token".equals(string(body(response), "error")))) {
            throw failed(response, "Google chưa xác nhận thu hồi quyền YouTube.");
        }
    }

    private static HttpRequest post(URI url, String data) {
        return HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json").POST(HttpRequest.BodyPublishers.ofString(data)).build();
    }

    private YouTubeHttpTransport.Response send(HttpRequest request) throws Failure {
        try { return transport.send(request); }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Failure("Đồng bộ YouTube bị ngắt.", false, null);
        } catch (IOException | IllegalArgumentException e) {
            throw new Failure("Không đọc được phản hồi YouTube trong giới hạn thời gian hoặc kích cỡ.", false, null);
        }
    }

    private JsonNode body(YouTubeHttpTransport.Response response) throws Failure {
        try {
            var body = json.readTree(response.body());
            if (body != null && body.isObject()) return body;
        } catch (RuntimeException ignored) { /* Do not propagate the response or credentials. */ }
        throw new Failure("Google trả phản hồi không hợp lệ.", false, null);
    }

    private static Failure failed(YouTubeHttpTransport.Response response, String defaultMessage) {
        if (response.status() == 429 || response.status() >= 500) {
            return new Failure("YouTube đang giới hạn yêu cầu hoặc tạm thời không khả dụng.", false,
                    YouTubeClient.retryAfter(response.retryAfter()));
        }
        return new Failure(defaultMessage, false, YouTubeClient.retryAfter(response.retryAfter()));
    }

    private static Failure invalidList() {
        return new Failure("Không đọc được trọn danh sách kênh đăng ký. Giữ dữ liệu trước đó.", false, null);
    }

    private static String encode(String text) { return URLEncoder.encode(text, StandardCharsets.UTF_8); }
    private static boolean present(String text) { return text != null && !text.isBlank(); }
    private static String string(JsonNode node, String field) {
        var value = node.path(field);
        return value.isString() ? value.asString() : null;
    }

    @FunctionalInterface
    interface Transport { YouTubeHttpTransport.Response send(HttpRequest request) throws IOException, InterruptedException; }

    public static final class Failure extends Exception {
        private final boolean revoked;
        private final Long retryAfter;

        Failure(String message, boolean revoked, Long retryAfter) {
            super(message);
            this.revoked = revoked;
            this.retryAfter = retryAfter;
        }
        public boolean revoked() { return revoked; }
        public Long retryAfter() { return retryAfter; }
    }
}
