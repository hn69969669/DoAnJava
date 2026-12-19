package vn.goctin.video.youtube;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class YouTubeHttpTransport {
    static final int MAX_BYTES = 2 * 1024 * 1024;

    @FunctionalInterface
    interface Get {
        Response get(URI uri, String key) throws IOException, InterruptedException;
    }

    record Response(int status, byte[] body, String retryAfter) {}

    private final String header;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    YouTubeHttpTransport(String header) {
        this.header = header;
    }

    Response get(URI uri, String key) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json").header(header, key).GET().build();
        return send(request);
    }

    Response send(HttpRequest request) throws IOException, InterruptedException {
        var future = http.sendAsync(request, ignored -> new LimitedBody());
        try {
            var received = future.get(9, TimeUnit.SECONDS);
            return new Response(received.statusCode(), received.body(),
                    received.headers().firstValue("Retry-After").orElse(null));
        } catch (TimeoutException | ExecutionException e) {
            future.cancel(true);
            throw new IOException("YouTube response could not be read.");
        } catch (InterruptedException e) {
            future.cancel(true);
            throw e;
        }
    }

    static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;

        @Override public CompletionStage<byte[]> getBody() { return result; }
        @Override public void onSubscribe(Flow.Subscription source) {
            subscription = source;
            source.request(1);
        }
        @Override public void onNext(List<ByteBuffer> buffers) {
            for (var buffer : buffers) {
                if (buffer.remaining() > MAX_BYTES - bytes.size()) {
                    subscription.cancel();
                    result.completeExceptionally(new IOException("YouTube response exceeded the size limit."));
                    return;
                }
                var chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                bytes.writeBytes(chunk);
            }
            subscription.request(1);
        }
        @Override public void onError(Throwable error) { result.completeExceptionally(error); }
        @Override public void onComplete() { result.complete(bytes.toByteArray()); }
    }
}
