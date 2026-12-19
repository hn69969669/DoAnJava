package vn.goctin.video.youtube;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YouTubeOAuthTest {
    private static final String FIRST = "UCabcdefghijklmnopqrstuv";
    private static final String SECOND = "UC1234567890123456789012";

    @Test void requestsExactReadOnlyScopeThenReadsAllPagesWithoutTokensInUrls() throws Exception {
        var stub = new Stub();
        stub.add(200, """
            {"access_token":"local-token","token_type":"Bearer","scope":"https://www.googleapis.com/auth/youtube.readonly"}
            """);
        stub.add(200, page(FIRST, "\"nextPageToken\":\"page+2\","));
        stub.add(200, page(SECOND, "\"pageInfo\":{\"totalResults\":2},"));
        var oauth = client(stub);
        assertThat(oauth.subscriptions(oauth.accessToken())).containsExactly(FIRST, SECOND);
        var refresh = stub.requests.getFirst();
        assertThat(refresh.method()).isEqualTo("POST");
        assertThat(refresh.uri().toString()).isEqualTo("https://oauth2.googleapis.com/token");
        var list = stub.requests.subList(1, 3);
        assertThat(list).allSatisfy(request -> {
            assertThat(request.header("Authorization")).isEqualTo("Bearer local-token");
            assertThat(request.uri().getPath()).isEqualTo("/youtube/v3/subscriptions");
            assertThat(request.uri().getRawQuery()).contains("mine=true", "maxResults=50")
                .doesNotContain("local-token", "refresh-token");
        });
        assertThat(list.getLast().uri().getRawQuery()).contains("pageToken=page%2B2");
    }

    @Test void rejectsPartialOrRepeatedSnapshotButAcceptsAnEmptyList() throws Exception {
        var stub = new Stub();
        var oauth = client(stub);
        stub.add(200, page(FIRST, "\"pageInfo\":{\"totalResults\":1001},"));
        assertThatThrownBy(() -> oauth.subscriptions("local-token"))
            .isInstanceOf(YouTubeOAuth.Failure.class).hasMessageContaining("trọn danh sách");
        stub.add(200, page(FIRST, "\"nextPageToken\":\"same\","));
        stub.add(200, page(SECOND, "\"nextPageToken\":\"same\","));
        assertThatThrownBy(() -> oauth.subscriptions("local-token")).isInstanceOf(YouTubeOAuth.Failure.class);
        stub.add(200, "{\"items\":[],\"pageInfo\":{\"totalResults\":0}}");
        assertThat(oauth.subscriptions("local-token")).isEmpty();
    }

    @Test void rejectsTerminalPagesWithoutAnExactTotal() {
        var stub = new Stub();
        var oauth = client(stub);
        stub.add(200, "{\"items\":[]}");
        stub.add(200, page(FIRST, ""));
        stub.add(200, page(FIRST, "\"pageInfo\":{\"totalResults\":4294967297},"));
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> oauth.subscriptions("local-token"))
                .isInstanceOf(YouTubeOAuth.Failure.class).hasMessageContaining("Giữ dữ liệu");
        }
    }

    @Test void refreshFailureRejectsWriteScopeAndRecognizesRevokedGrantWithoutLeakingDetails() throws Exception {
        var stub = new Stub();
        var oauth = client(stub);
        stub.add(200, """
            {"access_token":"local-token","token_type":"Bearer","scope":"https://www.googleapis.com/auth/youtube.force-ssl"}
            """);
        assertThatThrownBy(oauth::accessToken).hasMessageContaining("chỉ đọc").hasMessageNotContaining("local-token");
        stub.add(400, "{\"error\":\"invalid_grant\",\"error_description\":\"refresh-token\"}");
        assertThatThrownBy(oauth::accessToken).isInstanceOfSatisfying(YouTubeOAuth.Failure.class, failure -> {
            assertThat(failure.revoked()).isTrue();
            assertThat(failure.getMessage()).doesNotContain("refresh-token");
        });
        stub.add(400, "{\"error\":\"invalid_token\"}");
        oauth.revoke();
        assertThat(stub.requests.getLast().method()).isEqualTo("POST");
        assertThat(stub.requests.getLast().uri().toString()).isEqualTo("https://oauth2.googleapis.com/revoke");
    }

    private static YouTubeOAuth client(Stub stub) {
        return new YouTubeOAuth(new ObjectMapper(), true, "client-id", "client-secret", "refresh-token", stub);
    }

    private static String page(String id, String properties) {
        return "{" + properties + "\"items\":[{\"snippet\":{\"resourceId\":{\"channelId\":\"" + id + "\"}}}]}";
    }

    private record Request(URI uri, String method, String authorization) {
        Request(HttpRequest request) {
            this(request.uri(), request.method(), request.headers().firstValue("Authorization").orElse(""));
        }
        String header(String name) { return name.equals("Authorization") ? authorization : ""; }
    }

    private static final class Stub implements YouTubeOAuth.Transport {
        final List<Request> requests = new ArrayList<>();
        final ArrayDeque<YouTubeHttpTransport.Response> responses = new ArrayDeque<>();
        void add(int status, String data) {
            responses.add(new YouTubeHttpTransport.Response(status, data.getBytes(StandardCharsets.UTF_8), null));
        }
        @Override public YouTubeHttpTransport.Response send(HttpRequest request) {
            requests.add(new Request(request));
            return responses.remove();
        }
    }
}
