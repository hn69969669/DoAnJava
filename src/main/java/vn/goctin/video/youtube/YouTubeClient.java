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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import vn.goctin.video.youtube.YouTubeHttpTransport.Get;
import vn.goctin.video.youtube.YouTubeHttpTransport.Response;

@Service
public class YouTubeClient {
    private static final String BASE = "https://www.googleapis.com/youtube/v3/";
    private static final Pattern CHANNEL = Pattern.compile("UC[A-Za-z0-9_-]{22}");
    private static final Pattern VIDEO = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern PLAYLIST = Pattern.compile("[A-Za-z0-9_-]{2,128}");
    private static final int MAX_VIDEOS = 50;
    private final ObjectMapper json;
    private final boolean demo;
    private final Supplier<String> apiKey;
    private final Get transport;
    private final Get oauthTransport;

    @Autowired
    public YouTubeClient(ObjectMapper json, Environment env, YouTubeApiKey apiKey) {
        this(json, env.acceptsProfiles(Profiles.of("demo")), apiKey::credential,
                new YouTubeHttpTransport("x-goog-api-key")::get, new YouTubeHttpTransport("Authorization")::get);
    }

    YouTubeClient(ObjectMapper json, boolean demo, String apiKey, Get transport) {
        this(json, demo, () -> apiKey == null ? "" : apiKey.strip(), transport, transport);
    }

    YouTubeClient(ObjectMapper json, boolean demo, Supplier<String> apiKey, Get transport, Get oauthTransport) {
        this.json = json;
        this.demo = demo;
        this.apiKey = apiKey;
        this.transport = transport;
        this.oauthTransport = oauthTransport;
    }

    public enum Kind { CONFIG, BAD_ID, NOT_FOUND, AUTH, RATE_LIMITED, TEMPORARY, INVALID_RESPONSE }

    public static final class Failure extends Exception {
        private final Kind kind;
        private final Long retryAfterSeconds;

        private Failure(Kind kind, String message, Long retryAfterSeconds) {
            super(message);
            this.kind = kind;
            this.retryAfterSeconds = retryAfterSeconds;
        }

        public Kind kind() { return kind; }
        public Long retryAfterSeconds() { return retryAfterSeconds; }
    }

    public record Video(String id, String title, String excerpt, Instant publishedAt,
                        String thumbnailUrl, String duration, String url) {}
    public record Snapshot(String channelId, String channelTitle, List<Video> videos, List<String> unavailableIds) {}
    public record Lookup(List<Video> videos, List<String> unavailableIds) {}

    public boolean configured() { return !demo && !apiKey.get().isBlank(); }
    public static boolean validChannelId(String id) { return id != null && CHANNEL.matcher(id).matches(); }

    public Snapshot fetch(String channelId) throws Failure {
        return fetch(channelId, List.of());
    }

    public Snapshot fetch(String channelId, Collection<String> storedVideoIds) throws Failure {
        return fetch(channelId, storedVideoIds, transport, manualCredential(channelId));
    }

    public Snapshot fetchSubscribed(String channelId, Collection<String> storedVideoIds, String accessToken) throws Failure {
        if (demo || accessToken == null || accessToken.isBlank()) throw fail(Kind.CONFIG, "Chưa kết nối YouTube.");
        if (!validChannelId(channelId)) throw fail(Kind.BAD_ID, "Mã kênh YouTube không hợp lệ.");
        return fetch(channelId, storedVideoIds, oauthTransport, "Bearer " + accessToken);
    }

    private Snapshot fetch(String channelId, Collection<String> storedVideoIds, Get connection, String credential) throws Failure {
        JsonNode channels = items(request(connection, credential, "channels", Map.of("part", "snippet,contentDetails", "id", channelId,
                "fields", "items(id,snippet(title),contentDetails(relatedPlaylists(uploads)))")));
        JsonNode channel = null;
        for (var candidate : channels) {
            if (channelId.equals(string(candidate, "id"))) {
                channel = candidate;
                break;
            }
        }
        if (channel == null) throw fail(Kind.NOT_FOUND, "Không tìm thấy kênh YouTube công khai.");
        String name = bounded(string(channel.path("snippet"), "title"), 150);
        String playlist = string(channel.path("contentDetails").path("relatedPlaylists"), "uploads");
        if (name == null || playlist == null || !PLAYLIST.matcher(playlist).matches()) {
            throw fail(Kind.INVALID_RESPONSE, "YouTube không trả tên kênh hoặc danh sách video đã tải lên.");
        }
        var page = items(request(connection, credential, "playlistItems", Map.of("part", "contentDetails", "playlistId", playlist,
                "maxResults", Integer.toString(MAX_VIDEOS), "fields", "items(contentDetails(videoId))")));
        var ids = new LinkedHashSet<String>();
        for (var row : page) {
            String id = string(row.path("contentDetails"), "videoId");
            if (id == null || !VIDEO.matcher(id).matches()) {
                throw fail(Kind.INVALID_RESPONSE, "YouTube trả mục trong danh sách không có mã video hợp lệ.");
            }
            ids.add(id);
        }
        ids.addAll(storedVideoIds);
        var pending = new ArrayList<>(ids);
        var videos = new ArrayList<Video>();
        var unavailable = new ArrayList<String>();
        for (int from = 0; from < pending.size(); from += MAX_VIDEOS) {
            var result = verify(channelId, pending.subList(from, Math.min(from + MAX_VIDEOS, pending.size())), connection, credential);
            videos.addAll(result.videos());
            unavailable.addAll(result.unavailableIds());
        }
        return new Snapshot(channelId, name, List.copyOf(videos), List.copyOf(unavailable));
    }

    /** Checks only the IDs passed in; absence from an uploads page is not evidence of deletion. */
    public Lookup verify(String channelId, Collection<String> videoIds) throws Failure {
        return verify(channelId, videoIds, transport, manualCredential(channelId));
    }

    private Lookup verify(String channelId, Collection<String> videoIds, Get connection, String credential) throws Failure {
        if (videoIds == null || videoIds.size() > MAX_VIDEOS
                || videoIds.stream().anyMatch(id -> id == null || !VIDEO.matcher(id).matches())) {
            throw fail(Kind.BAD_ID, "Cần danh sách tối đa 50 mã video YouTube hợp lệ.");
        }
        var ids = new LinkedHashSet<>(videoIds);
        if (ids.isEmpty()) return new Lookup(List.of(), List.of());
        var response = items(request(connection, credential, "videos", Map.of("part", "snippet,status,contentDetails",
                "id", String.join(",", ids),
                "fields", "items(id,snippet(title,description,publishedAt,channelId,thumbnails),status(privacyStatus,embeddable),contentDetails(duration))")));
        var available = new HashMap<String, Video>();
        var seen = new HashSet<String>();
        for (var row : response) {
            String id = string(row, "id");
            if (id == null || !ids.contains(id) || !seen.add(id)) {
                throw fail(Kind.INVALID_RESPONSE, "YouTube trả mã video không khớp yêu cầu.");
            }
            if (connection == oauthTransport && row.path("status").path("embeddable").isBoolean()
                    && !row.path("status").path("embeddable").asBoolean()) continue;
            String privacy = string(row.path("status"), "privacyStatus");
            if (!Set.of("public", "unlisted", "private").contains(privacy == null ? "" : privacy)) {
                throw fail(Kind.INVALID_RESPONSE, "YouTube không trả trạng thái công khai của video.");
            }
            if (!"public".equals(privacy)) continue;
            var snippet = row.path("snippet");
            String owner = string(snippet, "channelId");
            String title = bounded(string(snippet, "title"), 600);
            if (owner == null || title == null) {
                throw fail(Kind.INVALID_RESPONSE, "YouTube không trả metadata video cần thiết.");
            }
            if (!channelId.equals(owner)) continue;
            String excerpt = bounded(string(snippet, "description"), 1500);
            String duration = duration(string(row.path("contentDetails"), "duration"));
            available.put(id, new Video(id, title, excerpt, instant(string(snippet, "publishedAt")),
                    thumbnail(snippet.path("thumbnails")), duration, "https://www.youtube.com/watch?v=" + id));
        }
        var videos = new ArrayList<Video>();
        var unavailable = new ArrayList<String>();
        for (String id : ids) {
            if (available.containsKey(id)) videos.add(available.get(id));
            else unavailable.add(id);
        }
        return new Lookup(List.copyOf(videos), List.copyOf(unavailable));
    }

    private String manualCredential(String channelId) throws Failure {
        String credential = demo ? "" : apiKey.get();
        if (credential.isBlank()) {
            throw fail(Kind.CONFIG, demo ? "Demo YouTube không gọi API."
                    : "Chưa có khóa YouTube; thêm khóa trên trang Video hoặc cấu hình YOUTUBE_API_KEY.");
        }
        if (!validChannelId(channelId)) throw fail(Kind.BAD_ID, "Nhập mã kênh bắt đầu bằng UC, không nhập URL.");
        return credential;
    }

    private JsonNode request(Get connection, String credential, String endpoint, Map<String, String> params) throws Failure {
        var query = new StringJoiner("&");
        params.forEach((key, value) -> query.add(key + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8)));
        Response response;
        try {
            response = connection.get(URI.create(BASE + endpoint + "?" + query), credential);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw fail(Kind.TEMPORARY, "Luồng kết nối YouTube đã bị ngắt.");
        } catch (IOException | IllegalArgumentException e) {
            throw fail(Kind.TEMPORARY, "Không nhận được phản hồi YouTube hợp lệ trong giới hạn thời gian và kích cỡ.");
        }
        if (response.status() != 200) throw providerFailure(response, credential.startsWith("Bearer "));
        try {
            return json.readTree(response.body());
        } catch (RuntimeException e) {
            throw fail(Kind.INVALID_RESPONSE, "YouTube trả dữ liệu JSON không hợp lệ.");
        }
    }

    private Failure providerFailure(Response response, boolean subscribed) {
        int code = response.status();
        Long after = retryAfter(response.retryAfter());
        if (code == 429 || (code == 403 && isQuota(response.body()))) {
            return new Failure(Kind.RATE_LIMITED, "YouTube đang giới hạn yêu cầu hoặc đã hết hạn mức.", after);
        }
        // A rejected playlist or unavailable video does not revoke the user's Google grant.
        if (subscribed && (code == 400 || code == 403)) {
            return new Failure(Kind.TEMPORARY, "Chưa đọc được video của kênh này.", after);
        }
        if (subscribed && code == 401) {
            return new Failure(Kind.AUTH, "Quyền đọc YouTube đã hết hạn. Hãy kết nối lại Google.", after);
        }
        if (code == 400 || code == 401 || code == 403) {
            return fail(Kind.AUTH, "YouTube từ chối yêu cầu; kiểm tra khóa và quyền truy cập API.");
        }
        if (code == 404) return fail(Kind.NOT_FOUND, "Không tìm thấy tài nguyên YouTube công khai.");
        if (code >= 500) return new Failure(Kind.TEMPORARY, "YouTube tạm thời không khả dụng.", after);
        return fail(Kind.INVALID_RESPONSE, "Phản hồi HTTP từ YouTube không được hỗ trợ (" + code + ").");
    }

    private boolean isQuota(byte[] body) {
        try {
            var error = json.readTree(body).path("error");
            if ("RESOURCE_EXHAUSTED".equals(string(error, "status"))) return true;
            for (var row : error.path("errors")) {
                String reason = string(row, "reason");
                if (reason != null && Set.of("quotaExceeded", "dailyLimitExceeded", "rateLimitExceeded",
                        "userRateLimitExceeded").contains(reason)) return true;
            }
        } catch (RuntimeException ignored) {
            // Do not surface or log provider response bodies, which could include credentials.
        }
        return false;
    }

    static Long retryAfter(String value) {
        if (value == null) return null;
        try { return Math.max(0, Long.parseLong(value)); }
        catch (NumberFormatException ignored) {
            try {
                return Math.max(0, Duration.between(Instant.now(),
                        ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).toSeconds());
            } catch (DateTimeParseException invalid) { return null; }
        }
    }

    private static JsonNode items(JsonNode result) throws Failure {
        if (result == null || !result.path("items").isArray() || result.path("items").size() > MAX_VIDEOS) {
            throw fail(Kind.INVALID_RESPONSE, "YouTube trả danh sách mục không hợp lệ.");
        }
        return result.path("items");
    }

    private static Failure fail(Kind kind, String message) { return new Failure(kind, message, null); }

    private static String string(JsonNode value, String name) {
        var child = value.path(name);
        return child.isString() ? child.asString() : null;
    }

    private static String bounded(String text, int max) {
        if (text == null || text.isBlank()) return null;
        text = text.strip();
        if (text.length() <= max) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max);
    }

    private static Instant instant(String value) {
        if (value == null) return null;
        try { return Instant.parse(value); } catch (DateTimeParseException e) { return null; }
    }

    private static String duration(String value) {
        if (value == null || value.length() > 60) return null;
        try {
            var d = Duration.parse(value);
            return d.isNegative() ? null : d.toString();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String thumbnail(JsonNode thumbs) {
        for (String size : List.of("medium", "high", "default", "standard", "maxres")) {
            String url = string(thumbs.path(size), "url");
            if (url == null || url.length() > 2048) continue;
            try {
                URI parsed = URI.create(url);
                if ("https".equalsIgnoreCase(parsed.getScheme()) && parsed.getHost() != null
                        && Set.of("i.ytimg.com", "img.youtube.com").contains(parsed.getHost().toLowerCase(Locale.ROOT))
                        && parsed.getRawUserInfo() == null && parsed.getPort() == -1) return url;
            } catch (IllegalArgumentException ignored) {
                // A malformed image URL must not prevent reading the video metadata.
            }
        }
        return null;
    }
}
