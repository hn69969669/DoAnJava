package vn.goctin.video.youtube;

import vn.goctin.video.youtube.YouTubeOAuth.Failure;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

/** One short-lived browser transaction. Neither endpoint nor redirect comes from the client file. */
final class YouTubeEnrollment {
    private static final String AUTHORIZE = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private static final int CLIENT_LIMIT = 16 * 1024;

    record Client(String id, String secret) {
        @Override public String toString() { return "OAuth client [private]"; }
    }
    record Grant(Client client, String refresh) {
        @Override public String toString() { return "OAuth grant [private]"; }

        byte[] serialize(ObjectMapper mapper) {
            return mapper.writeValueAsBytes(Map.of("client_id", client.id(), "client_secret", client.secret(),
                    "refresh_token", refresh));
        }
    }

    private final Client client;
    private final String session;
    private final int port;
    private final Instant expires;
    private final String verifier = random(48);
    private final String state = random(32);

    YouTubeEnrollment(Client client, String session, int port, Instant now) throws Failure {
        if (session == null || session.isBlank() || port < 1 || port > 65535) throw expired();
        this.client = client;
        this.session = session;
        this.port = port;
        this.expires = now.plusSeconds(300);
    }

    Client client() { return client; }

    boolean matches(String candidate, String browser) {
        return candidate != null && candidate.length() == state.length() && session.equals(browser)
                && MessageDigest.isEqual(state.getBytes(StandardCharsets.US_ASCII),
                    candidate.getBytes(StandardCharsets.UTF_8));
    }

    private String redirect() {
        return "http://127.0.0.1:" + port + "/videos/oauth/callback";
    }

    URI authorizationUri() {
        String challenge;
        try {
            challenge = BASE64.encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable");
        }
        return URI.create(AUTHORIZE + "?client_id=" + encode(client.id())
                + "&redirect_uri=" + encode(redirect()) + "&response_type=code"
                + "&scope=" + encode(YouTubeOAuth.READ_ONLY)
                + "&access_type=offline&prompt=consent%20select_account"
                + "&state=" + state + "&code_challenge=" + challenge + "&code_challenge_method=S256");
    }

    String exchangeBody(String code, int callbackPort, Instant now) throws Failure {
        if (port != callbackPort || !now.isBefore(expires) || !validValue(code)) throw expired();
        return "grant_type=authorization_code&client_id=" + encode(client.id())
                + "&client_secret=" + encode(client.secret())
                + "&code=" + encode(code) + "&code_verifier=" + encode(verifier)
                + "&redirect_uri=" + encode(redirect());
    }

    static Client desktop(ObjectMapper mapper, String source) throws Failure {
        if (source != null && source.length() <= CLIENT_LIMIT
                && source.getBytes(StandardCharsets.UTF_8).length <= CLIENT_LIMIT) {
            try {
                var root = mapper.readTree(source.startsWith("\ufeff") ? source.substring(1) : source);
                if (root != null && !root.has("web")) return client(root.path("installed"));
            } catch (RuntimeException ignored) { /* no uploaded content in errors */ }
        }
        throw clientFileError();
    }

    static Grant read(ObjectMapper mapper, byte[] bytes) throws Failure {
        if (bytes == null || bytes.length == 0 || bytes.length > 32 * 1024) throw clientFileError();
        try {
            JsonNode data = mapper.readTree(bytes);
            if (data != null && data.isObject()) {
                var refresh = data.path("refresh_token");
                if (refresh.isString() && validValue(refresh.asString())) {
                    return new Grant(client(data), refresh.asString());
                }
            }
        } catch (RuntimeException ignored) { /* no vault details in errors */ }
        throw clientFileError();
    }

    private static Client client(JsonNode node) throws Failure {
        var id = node.path("client_id");
        var secret = node.path("client_secret");
        if (!id.isString() || !id.asString().matches("[A-Za-z0-9-]{1,256}\\.apps\\.googleusercontent\\.com")
                || !secret.isString() || !validValue(secret.asString())) throw clientFileError();
        return new Client(id.asString(), secret.asString());
    }

    static boolean validValue(String value) {
        return value != null && value.length() <= 4096 && value.matches("[!-~]+");
    }

    private static String random(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return BASE64.encodeToString(bytes);
    }

    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    static Failure expired() {
        return new Failure("Phiên kết nối không hợp lệ hoặc đã hết hạn. Bắt đầu lại từ mục Video.", false, null);
    }

    private static Failure clientFileError() {
        return new Failure("Hãy chọn tệp JSON ứng dụng OAuth Desktop của Google, không phải API key.", false, null);
    }
}
