package vn.goctin.video.youtube;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpRequest;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/** In-memory credentials and transport. No real Google calls, keys, Windows vault or account data. */
final class OAuthFixture implements OAuthVault, YouTubeOAuth.Transport {
    static final String CLIENT = """
            {"installed":{"client_id":"123-secret.apps.googleusercontent.com","client_secret":"test-secret"}}
            """;
    static final String GRANT = """
            {"access_token":"fixture-access","refresh_token":"fixture-refresh","token_type":"Bearer",
             "scope":"https://www.googleapis.com/auth/youtube.readonly"}
            """;
    private volatile byte[] saved;
    private int version;
    @Override public String version() { return Integer.toString(version); }
    byte[] legacy;
    String grant = GRANT;
    volatile int exchanges;
    volatile String owner = "UC0000000000000000000001";

    static Map<String, String> query(URI uri) {
        return Arrays.stream(uri.getRawQuery().split("&")).map(part -> part.split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], UTF_8)));
    }

    @Override public byte[] load() { var data = saved; return data == null ? null : data.clone(); }
    @Override public boolean persistent() { return true; }
    @Override public void save(byte[] value) { saved = value.clone(); version++; }
    @Override public void clear() { saved = null; version++; }
    @Override public byte[] loadLegacy() { return legacy == null ? null : legacy.clone(); }
    @Override public boolean legacyAvailable() { return legacy != null; }

    @Override public YouTubeHttpTransport.Response send(HttpRequest request) {
        if (request.uri().toString().equals("https://oauth2.googleapis.com/token")) {
            assertThat(request.method()).isEqualTo("POST");
            exchanges++;
            return new YouTubeHttpTransport.Response(200, grant.getBytes(UTF_8), null);
        }
        assertThat(request.uri().getHost()).isEqualTo("www.googleapis.com");
        if (request.uri().getPath().equals("/youtube/v3/channels")) {
            assertThat(request.uri().getRawQuery()).contains("mine=true").doesNotContain("fixture-access");
            assertThat(request.headers().firstValue("Authorization")).contains("Bearer fixture-access");
            var result = """
                {"pageInfo":{"totalResults":1},"items":[{"id":"%s","snippet":{"title":"Chủ thử"}}]}
                """.formatted(owner);
            return new YouTubeHttpTransport.Response(200, result.getBytes(UTF_8), null);
        }
        assertThat(request.uri().getPath()).isEqualTo("/youtube/v3/subscriptions");
        assertThat(request.uri().getRawQuery()).contains("mine=true").doesNotContain("fixture-access");
        assertThat(request.headers().firstValue("Authorization")).contains("Bearer fixture-access");
        String data = """
                {"pageInfo":{"totalResults":2},"items":[
                  {"snippet":{"title":"Kênh đầu","resourceId":{"channelId":"UCabcdefghijklmnopqrstuv"}}},
                  {"snippet":{"title":"Kênh sau","resourceId":{"channelId":"UC1234567890123456789012"}}}
                ]}
                """;
        return new YouTubeHttpTransport.Response(200, data.getBytes(UTF_8), null);
    }
}
