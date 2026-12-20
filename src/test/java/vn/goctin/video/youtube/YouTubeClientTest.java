package vn.goctin.video.youtube;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.*;

class YouTubeClientTest {
    private static final String CHANNEL = "UCabcdefghijklmnopqrstuv";
    private static final String PLAYLIST = "UUabcdefghijklmnopqrstuv";
    private static final String PUBLIC = "abcde123456";
    private static final String PRIVATE = "abcde123457";
    private static final String REMOVED = "abcde123458";
    private static final String KEY = "synthetic-test-key";

    @Test void fetchesOfficialEndpointsAndFiltersPrivateOrMissingVideos() throws Exception {
        var stub = new Stub();
        stub.add(200, """
            {"items":[{"id":"%s","snippet":{"title":"Kênh thử"},
                       "contentDetails":{"relatedPlaylists":{"uploads":"%s"}}}]}
            """.formatted(CHANNEL, PLAYLIST));
        stub.add(200, """
            {"items":[{"contentDetails":{"videoId":"%s"}},{"contentDetails":{"videoId":"%s"}},
                      {"contentDetails":{"videoId":"%s"}},{"contentDetails":{"videoId":"%s"}}]}
            """.formatted(PUBLIC, PRIVATE, REMOVED, PUBLIC));
        stub.add(200, """
            {"items":[{"id":"%s","status":{"privacyStatus":"public"},
               "snippet":{"channelId":"%s","title":"Video mẫu","description":"Trích đoạn",
                          "publishedAt":"2026-12-09T00:00:00Z",
                          "thumbnails":{"medium":{"url":"https://i.ytimg.com/vi/%s/mqdefault.jpg"}}},
               "contentDetails":{"duration":"PT3M"}},
              {"id":"%s","status":{"privacyStatus":"private"}}]}
            """.formatted(PUBLIC, CHANNEL, PUBLIC, PRIVATE));

        var snapshot = client(stub).fetch(CHANNEL);

        assertThat(stub.requests).extracting(URI::getPath)
            .containsExactly("/youtube/v3/channels", "/youtube/v3/playlistItems", "/youtube/v3/videos");
        assertThat(stub.requests).allSatisfy(uri -> {
            assertThat(uri.getScheme()).isEqualTo("https");
            assertThat(uri.getHost()).isEqualTo("www.googleapis.com");
            assertThat(uri.toString()).doesNotContain(KEY);
        });
        assertThat(stub.requests.getFirst().getQuery().split("&"))
            .contains("fields=items(id,snippet(title),contentDetails(relatedPlaylists(uploads)))");
        assertThat(stub.requests.get(1).getQuery()).contains("playlistId=" + PLAYLIST, "maxResults=50");
        assertThat(stub.requests.get(2).getQuery()).contains("id=" + PUBLIC + "," + PRIVATE + "," + REMOVED);
        assertThat(snapshot.channelId()).isEqualTo(CHANNEL);
        assertThat(snapshot.channelTitle()).isEqualTo("Kênh thử");
        assertThat(snapshot.videos()).singleElement().satisfies(video -> {
            assertThat(video.id()).isEqualTo(PUBLIC);
            assertThat(video.title()).isEqualTo("Video mẫu");
            assertThat(video.duration()).isEqualTo("PT3M");
            assertThat(video.publishedAt()).isEqualTo(Instant.parse("2026-12-09T00:00:00Z"));
            assertThat(video.thumbnailUrl()).startsWith("https://i.ytimg.com/");
            assertThat(video.url()).isEqualTo("https://www.youtube.com/watch?v=" + PUBLIC);
        });
        assertThat(snapshot.unavailableIds()).containsExactly(PRIVATE, REMOVED);
    }

    @Test void missingKeyDemoAndInvalidIdsNeverContactProvider() {
        var stub = new Stub();
        var missing = new YouTubeClient(new ObjectMapper(), false, null, stub);
        var demo = new YouTubeClient(new ObjectMapper(), true, KEY, stub);
        assertThat(missing.configured()).isFalse();
        assertThat(demo.configured()).isFalse();
        assertFailure(() -> missing.fetch(CHANNEL), YouTubeClient.Kind.CONFIG);
        assertFailure(() -> demo.fetch(CHANNEL), YouTubeClient.Kind.CONFIG);
        assertFailure(() -> client(stub).fetch("https://example.org/x"), YouTubeClient.Kind.BAD_ID);
        assertThat(stub.requests).isEmpty();
    }

    @Test void checksStoredIdsExactlyOnceAcrossBatches() throws Exception {
        var stored = new ArrayList<>(IntStream.range(0, 51).mapToObj(i -> "old%08d".formatted(i)).toList());
        stored.addFirst(PUBLIC);
        var stub = new Stub();
        stub.add(200, """
            {"items":[{"id":"%s","snippet":{"title":"Kênh thử"},
                       "contentDetails":{"relatedPlaylists":{"uploads":"%s"}}}]}
            """.formatted(CHANNEL, PLAYLIST));
        stub.add(200, """
            {"items":[{"contentDetails":{"videoId":"%s"}}]}
            """.formatted(PUBLIC));
        stub.add(200, "{\"items\":[]}");
        stub.add(200, "{\"items\":[]}");

        var snapshot = client(stub).fetch(CHANNEL, stored);

        assertThat(stub.requests).hasSize(4);
        assertThat(stub.requests.get(2).getQuery().split("&"))
            .contains("id=" + String.join(",", stored.subList(0, 50)));
        assertThat(stub.requests.get(3).getQuery().split("&"))
            .contains("id=" + String.join(",", stored.subList(50, 52)));
        assertThat(snapshot.unavailableIds()).containsExactlyElementsOf(stored);
    }

    @Test void channelFailureDoesNotClaimRevocationOrDiscardRetryAfter() {
        var stub = new Stub();
        var client = new YouTubeClient(new ObjectMapper(), false, () -> KEY, stub, (uri, bearer) -> {
            assertThat(bearer).isEqualTo("Bearer fixture");
            return stub.responses.remove();
        });
        stub.responses.add(new YouTubeHttpTransport.Response(403, new byte[0], "2400"));
        assertThatThrownBy(() -> client.fetchSubscribed(CHANNEL, List.of(), "fixture"))
                .isInstanceOfSatisfying(YouTubeClient.Failure.class, failure -> {
                    assertThat(failure.kind()).isEqualTo(YouTubeClient.Kind.TEMPORARY);
                    assertThat(failure.retryAfterSeconds()).isEqualTo(2400L);
                });
        stub.add(401, "{}");
        assertFailure(() -> client.fetchSubscribed(CHANNEL, List.of(), "fixture"), YouTubeClient.Kind.AUTH);
        stub.add(403, "{}");
        assertFailure(() -> client.fetch(CHANNEL), YouTubeClient.Kind.AUTH);
    }

    @Test void quotaAuthorizationAndRetryAfterAreSafeToReport() {
        var stub = new Stub();
        stub.add(403, """
            {"error":{"message":"synthetic-test-key","errors":[{"reason":"quotaExceeded"}]}}
            """);
        stub.responses.add(new YouTubeHttpTransport.Response(429, new byte[0], "18"));
        stub.add(401, "{\"error\":{\"message\":\"synthetic-test-key\"}}");
        var client = client(stub);
        assertFailure(() -> client.fetch(CHANNEL), YouTubeClient.Kind.RATE_LIMITED);
        assertThatThrownBy(() -> client.fetch(CHANNEL)).isInstanceOfSatisfying(YouTubeClient.Failure.class, failure -> {
            assertThat(failure.kind()).isEqualTo(YouTubeClient.Kind.RATE_LIMITED);
            assertThat(failure.retryAfterSeconds()).isEqualTo(18L);
        });
        assertFailure(() -> client.fetch(CHANNEL), YouTubeClient.Kind.AUTH);
    }

    @Test void malformedOrUnexpectedResponseCannotMarkStoredVideosUnavailable() {
        var stub = new Stub();
        stub.add(200, "{\"unexpected\":[]}");
        stub.add(200, "{\"items\":[{\"id\":\"" + PRIVATE + "\"}]}");
        stub.add(200, "{\"items\":[{\"id\":\"" + PUBLIC + "\"}]}");
        var client = client(stub);
        for (int i = 0; i < 3; i++) {
            assertFailure(() -> client.verify(CHANNEL, List.of(PUBLIC)), YouTubeClient.Kind.INVALID_RESPONSE);
        }
    }

    @Test void onlyChecksExplicitIdsAndRejectsUntrustedThumbnails() throws Exception {
        var stub = new Stub();
        stub.add(200, """
            {"items":[{"id":"%s","status":{"privacyStatus":"public"},
                 "snippet":{"channelId":"%s","title":"Public","thumbnails":{"medium":{"url":"https://example.org/i.png"}}}},
                {"id":"%s","status":{"privacyStatus":"public"},
                 "snippet":{"channelId":"UC1234567890123456789012","title":"Other channel"}}]}
            """.formatted(PUBLIC, CHANNEL, PRIVATE));
        var client = client(stub);
        assertFailure(() -> client.verify(CHANNEL, Collections.nCopies(51, PUBLIC)), YouTubeClient.Kind.BAD_ID);
        assertThat(client.verify(CHANNEL, List.of()).unavailableIds()).isEmpty();
        assertThat(stub.requests).isEmpty();
        var output = client.verify(CHANNEL, List.of(PUBLIC, PRIVATE));
        assertThat(output.videos()).singleElement().satisfies(item -> {
            assertThat(item.thumbnailUrl()).isNull();
            assertThat(item.duration()).isNull();
            assertThat(item.publishedAt()).isNull();
        });
        assertThat(output.unavailableIds()).containsExactly(PRIVATE);
    }

    private static YouTubeClient client(Stub stub) {
        return new YouTubeClient(new ObjectMapper(), false, KEY, stub);
    }
    private static void assertFailure(ThrowingCallable work, YouTubeClient.Kind kind) {
        assertThatThrownBy(work).isInstanceOfSatisfying(YouTubeClient.Failure.class, failure -> {
            assertThat(failure.kind()).isEqualTo(kind);
            assertThat(failure.getMessage()).doesNotContain(KEY);
        });
    }
    private static final class Stub implements YouTubeHttpTransport.Get {
        final List<URI> requests = new ArrayList<>();
        final Queue<YouTubeHttpTransport.Response> responses = new ArrayDeque<>();
        void add(int code, String json) {
            responses.add(new YouTubeHttpTransport.Response(code, json.getBytes(StandardCharsets.UTF_8), null));
        }
        @Override public YouTubeHttpTransport.Response get(URI uri, String key) {
            assertThat(key).isEqualTo(KEY);
            requests.add(uri);
            return responses.remove();
        }
    }
}
