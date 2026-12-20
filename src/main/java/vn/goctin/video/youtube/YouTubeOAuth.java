package vn.goctin.video.youtube;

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
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import vn.goctin.video.youtube.YouTubeEnrollment.Client;
import vn.goctin.video.youtube.YouTubeEnrollment.Grant;
import java.util.LinkedHashSet;
import java.util.List;

@Service
public class YouTubeOAuth {
    public static final String READ_ONLY = "https://www.googleapis.com/auth/youtube.readonly";
    private static final URI TOKEN_URL = URI.create("https://oauth2.googleapis.com/token");
    private static final URI REVOKE_URL = URI.create("https://oauth2.googleapis.com/revoke");
    private static final String SUBSCRIPTIONS = "https://www.googleapis.com/youtube/v3/subscriptions"
            + "?part=snippet&mine=true&order=alphabetical&maxResults=50"
            + "&fields=" + encode("nextPageToken,pageInfo(totalResults),items(snippet(title,channelId,resourceId(channelId)))");
    private static final int MAX_PAGES = 100;
    private final ObjectMapper json;
    private final Transport transport;
    private final Clock clock;
    private final OAuthVault vault;
    private volatile Grant grant;
    private volatile String vaultVersion;
    private volatile long revision;
    public long revision() { return revision; }
    private volatile Map<String, String> titles = Map.of();
    private YouTubeEnrollment pending;

    @Autowired
    YouTubeOAuth(ObjectMapper json, Environment env) {
        this(json, new YouTubeHttpTransport("Authorization")::send, Clock.systemUTC(), localVault(env));
        if (vault == null && allowed(env)
                && Boolean.TRUE.equals(env.getProperty("GOCTIN_YOUTUBE_SYNC_ENABLED", Boolean.class, false))) {
            grant = external(env.getProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_ID"),
                    env.getProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_SECRET"),
                    env.getProperty("GOCTIN_YOUTUBE_OAUTH_REFRESH_TOKEN"));
        }
    }

    private static boolean allowed(Environment env) {
        return !env.acceptsProfiles(Profiles.of("demo", "test", "m4"))
                && List.of("127.0.0.1", "::1", "localhost").contains(env.getProperty("server.address", ""));
    }

    private static OAuthVault localVault(Environment env) {
        if (!allowed(env) || !"127.0.0.1".equals(env.getProperty("server.address"))
                || !Boolean.TRUE.equals(env.getProperty("GOCTIN_YOUTUBE_SYNC_ENABLED", Boolean.class, true))
                || present(env.getProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_ID"))
                || present(env.getProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_SECRET"))
                || present(env.getProperty("GOCTIN_YOUTUBE_OAUTH_REFRESH_TOKEN"))) return null;
        return OAuthVault.currentUser();
    }

    YouTubeOAuth(ObjectMapper json, boolean enabled, String clientId, String clientSecret, String refreshToken, Transport transport) {
        this(json, transport, Clock.systemUTC(), null);
        if (enabled) grant = external(clientId, clientSecret, refreshToken);
    }

    private static Grant external(String id, String secret, String refresh) {
        return present(id) && present(secret) && present(refresh) ? new Grant(new Client(id, secret), refresh) : null;
    }

    YouTubeOAuth(ObjectMapper json, Transport transport, Clock clock, OAuthVault vault) {
        this.json = json;
        this.transport = transport;
        this.clock = clock;
        this.vault = vault;
        if (vault != null) {
            try {
                vaultVersion = vault.version();
                byte[] bytes = vault.load();
                if (bytes != null && vaultVersion.equals(vault.version())) grant = YouTubeEnrollment.read(json, bytes);
            } catch (Failure | IOException | RuntimeException ignored) {
                // No automatic fallback to the previous account. A new sign-in remains possible.
            }
        }
    }

    // Another running profile can replace the Windows connection. Reject stale writes until reopened.
    public boolean currentConnection() {
        if (vault == null || vaultVersion == null) return true;
        try { return vaultVersion.equals(vault.version()); }
        catch (IOException | RuntimeException ignored) { return false; }
    }

    public boolean configured() { return grant != null; }
    public boolean editable() { return vault != null; }
    public boolean hasClient() { return grant != null; }
    public boolean persistent() { return editable() && vault.persistent(); }
    public boolean legacyAvailable() { return editable() && !configured() && vault.legacyAvailable(); }

    public synchronized URI begin(String desktopClientJson, String sessionId, int localPort) throws Failure {
        requireEditable();
        Client client = !present(desktopClientJson) && grant != null
                ? grant.client() : YouTubeEnrollment.desktop(json, desktopClientJson);
        pending = new YouTubeEnrollment(client, sessionId, localPort, clock.instant());
        return pending.authorizationUri();
    }

    public synchronized void cancel(String state, String sessionId) {
        if (pending != null && pending.matches(state, sessionId)) pending = null;
    }

    public synchronized void complete(String state, String code, String sessionId, int localPort) throws Failure {
        requireEditable();
        if (pending == null || !pending.matches(state, sessionId)) throw YouTubeEnrollment.expired();
        var attempt = pending;
        pending = null; // Consume before any I/O, including a failed or timed-out exchange.
        var response = send(post(TOKEN_URL, attempt.exchangeBody(code, localPort, clock.instant())));
        if (response.status() != 200) throw failed(response, "Google chưa cấp quyền. Hãy kết nối lại.");
        var data = body(response);
        String refresh = string(data, "refresh_token");
        if (!READ_ONLY.equals(string(data, "scope")) || !YouTubeEnrollment.validValue(refresh)
                || !validBearer(data)) {
            throw new Failure("Thiếu quyền chỉ đọc YouTube hoặc quyền cập nhật nền. Hãy kết nối lại.", false, null);
        }
        store(new Grant(attempt.client(), refresh));
    }

    /** User-approved migration only. Never update or delete the previous application's vault. */
    public synchronized void useLegacy() throws Failure {
        requireEditable();
        if (!legacyAvailable()) throw new Failure("Không có hồ sơ cũ để kết nối.", false, null);
        try {
            store(YouTubeEnrollment.read(json, vault.loadLegacy()));
        } catch (IOException | RuntimeException ex) {
            throw storageFailure();
        }
    }

    private void store(Grant next) throws Failure {
        try {
            byte[] data = next.serialize(json);
            vault.save(data);
            vaultVersion = vault.version();
        } catch (IOException | RuntimeException ex) {
            throw storageFailure();
        }
        revision++;
        grant = next;
        titles = Map.of();
        pending = null;
    }

    /** Local disconnect only. Revoking at Google is separate, especially for an imported grant. */
    public synchronized void disconnect() throws Failure {
        requireEditable();
        pending = null;
        try {
            vault.clear();
            vaultVersion = vault.version();
        } catch (IOException | RuntimeException ex) {
            throw storageFailure();
        }
        revision++;
        grant = null;
        titles = Map.of();
    }

    private void requireEditable() throws Failure {
        if (!currentConnection()) throw changedVault();
        if (!editable()) throw new Failure("Không thể đổi tài khoản trong cấu hình chạy này.", false, null);
    }

    private static Failure storageFailure() {
        return new Failure("Không thể mở hoặc cập nhật kho kết nối YouTube trên máy này.", false, null);
    }

    private static Failure changedVault() {
        return new Failure("Kết nối Google đã đổi ở hồ sơ khác. Hãy mở lại Góc Tin.", true, null);
    }

    private Grant requiredGrant() throws Failure {
        if (!currentConnection()) throw changedVault();
        Grant active = grant;
        if (active == null) throw new Failure("Chưa kết nối YouTube cá nhân.", false, null);
        return active;
    }

    private static boolean validBearer(JsonNode data) {
        String token = string(data, "access_token");
        return present(token) && token.matches("[A-Za-z0-9._~+/-]{1,4096}={0,2}")
                && "Bearer".equalsIgnoreCase(string(data, "token_type"));
    }

    public String accessToken() throws Failure {
        var active = requiredGrant();
        var response = send(post(TOKEN_URL, "grant_type=refresh_token&client_id=" + encode(active.client().id())
                + "&client_secret=" + encode(active.client().secret()) + "&refresh_token=" + encode(active.refresh())));
        if (active != grant) throw YouTubeEnrollment.expired();
        if (response.status() != 200) {
            if (response.status() == 400 && "invalid_grant".equals(string(body(response), "error"))) {
                throw new Failure("Kết nối YouTube đã hết hạn hoặc bị thu hồi. Bấm Kết nối lại để cấp quyền đọc.", true, null);
            }
            throw failed(response, "Google không làm mới được quyền đọc YouTube.");
        }
        var body = body(response);
        var token = string(body, "access_token");
        var scope = string(body, "scope");
        if (!validBearer(body) || (scope != null && !READ_ONLY.equals(scope.strip()))) {
            throw new Failure("Google không trả thông tin cấp quyền chỉ đọc hợp lệ.", false, null);
        }
        return token;
    }

    public record Owner(String id, String title) {}

    /** The authenticated channel is distinct from all channels it follows. */
    public Owner owner(String accessToken) throws Failure {
        var active = requiredGrant();
        var uri = URI.create("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true"
            + "&maxResults=2&fields=" + encode("nextPageToken,pageInfo(totalResults),items(id,snippet(title))"));
        var response = send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8))
            .header("Accept", "application/json").header("Authorization", "Bearer " + accessToken).GET().build());
        if (active != grant) throw YouTubeEnrollment.expired();
        if (response.status() != 200) throw failed(response, "Chưa xác minh được tài khoản.");
        var page = body(response);
        var items = page.path("items");
        var id = string(items.path(0), "id");
        var total = page.path("pageInfo").path("totalResults");
        // Some read-only accounts have subscriptions but no public channel in channels.list.
        // snippet.channelId is the subscriber. resourceId.channelId is only a followed channel.
        if ((items.isMissingNode() || (items.isArray() && items.isEmpty()))
                && total.isIntegralNumber() && total.canConvertToInt()
                && total.asInt() == 0 && !page.has("nextPageToken")) {
            var subscribers = new HashSet<String>();
            subscriptions(accessToken, () -> false, subscribers);
            if (active != grant) throw YouTubeEnrollment.expired();
            if (subscribers.size() == 1) {
                String subscriber = subscribers.iterator().next();
                return new Owner(subscriber, "Tài khoản YouTube");
            }
        }
        if (!items.isArray() || items.size() != 1 || !total.isIntegralNumber() || !total.canConvertToInt() || total.asInt() != 1
                || page.has("nextPageToken") || !YouTubeClient.validChannelId(id)) {
            throw new Failure("Không xác định được một kênh chủ duy nhất. Hãy kết nối lại Google.", true, null);
        }
        var title = string(items.path(0).path("snippet"), "title");
        return new Owner(id, present(title) && title.length() <= 512 ? title : id);
    }

    public List<String> subscriptions(String accessToken) throws Failure {
        return subscriptions(accessToken, () -> false);
    }

    public List<String> subscriptions(String accessToken, java.util.function.BooleanSupplier cancelled) throws Failure {
        return subscriptions(accessToken, cancelled, null);
    }

    private List<String> subscriptions(String accessToken, java.util.function.BooleanSupplier cancelled,
                                       java.util.Set<String> subscribers) throws Failure {
        var active = requiredGrant();
        var labels = new LinkedHashMap<String, String>();
        var ids = new LinkedHashSet<String>();
        var tokens = new HashSet<String>();
        Integer reported = null;
        String next = "";
        for (int i = 0; i < MAX_PAGES; i++) {
            if (active != grant || cancelled.getAsBoolean()) throw new Failure("Đồng bộ YouTube đã tạm dừng.", false, null);
            var request = HttpRequest.newBuilder(URI.create(SUBSCRIPTIONS + next))
                    .timeout(Duration.ofSeconds(8)).header("Accept", "application/json")
                    .header("Authorization", "Bearer " + accessToken).GET().build();
            var response = send(request);
            if (response.status() != 200) {
                throw failed(response, "Chưa đọc được danh sách kênh đăng ký.");
            }
            var page = body(response);
            var items = page.path("items");
            if (!items.isArray() || items.size() > 50) throw invalidList();
            for (var row : items) {
                if (subscribers != null) {
                    String subscriber = string(row.path("snippet"), "channelId");
                    if (!YouTubeClient.validChannelId(subscriber)) throw invalidList();
                    subscribers.add(subscriber);
                    if (subscribers.size() != 1) throw invalidList();
                }
                String id = string(row.path("snippet").path("resourceId"), "channelId");
                if (!YouTubeClient.validChannelId(id) || !ids.add(id)) throw invalidList();
                var title = string(row.path("snippet"), "title");
                labels.put(id, present(title) && title.length() <= 512 ? title.strip() : id);
            }
            var total = page.path("pageInfo").path("totalResults");
            if (!total.isMissingNode()) {
                if (!total.isIntegralNumber() || !total.canConvertToInt() || total.asInt() < ids.size()
                        || (reported != null && reported != total.asInt())) throw invalidList();
                reported = total.asInt();
            }
            var token = page.get("nextPageToken");
            if (token == null) {
                // An omitted or truncated total is not proof that missing channels were unsubscribed.
                if (ids.size() == MAX_PAGES * 50 || !total.isIntegralNumber()
                        || !total.canConvertToInt() || total.asInt() != ids.size()) {
                    throw invalidList();
                }
                synchronized (this) {
                    if (active != grant) throw YouTubeEnrollment.expired();
                    if (subscribers == null) titles = Map.copyOf(labels);
                }
                return List.copyOf(ids);
            }
            if (items.isEmpty() || !token.isString() || !present(token.asString()) || token.asString().length() > 1024
                    || !tokens.add(token.asString())) throw invalidList();
            next = "&pageToken=" + encode(token.asString());
        }
        // Do not reconcile from an incomplete snapshot, including a provider pagination limit.
        throw invalidList();
    }

    public Map<String, String> subscriptionTitles() { return titles; }

    public void revoke() throws Failure {
        var response = send(post(REVOKE_URL, "token=" + encode(requiredGrant().refresh())));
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
        if (response.status() == 401) {
            return new Failure("Quyền đọc YouTube đã hết hạn. Hãy kết nối lại Google.", true,
                    YouTubeClient.retryAfter(response.retryAfter()));
        }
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
