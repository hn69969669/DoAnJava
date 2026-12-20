package vn.goctin.video.youtube;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YouTubeHttpTransportTest {
    @Test
    void acceptsResponseAtByteLimitAcrossChunks() {
        var body = new YouTubeHttpTransport.LimitedBody();
        var source = new SubscriptionProbe();
        body.onSubscribe(source);
        int half = YouTubeHttpTransport.MAX_BYTES / 2;
        body.onNext(List.of(ByteBuffer.allocate(half)));
        body.onNext(List.of(ByteBuffer.allocate(half)));
        body.onComplete();

        assertThat(body.getBody().toCompletableFuture().join()).hasSize(2 * half);
        assertThat(source.cancelled).isFalse();
    }

    @Test
    void cancelsResponseWhenNextChunkWouldExceedLimit() {
        var body = new YouTubeHttpTransport.LimitedBody();
        var source = new SubscriptionProbe();
        body.onSubscribe(source);
        body.onNext(List.of(ByteBuffer.allocate(YouTubeHttpTransport.MAX_BYTES)));
        body.onNext(List.of(ByteBuffer.wrap(new byte[] {1})));

        assertThatThrownBy(() -> body.getBody().toCompletableFuture().join())
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(IOException.class);
        assertThat(source.cancelled).isTrue();
        assertThat(source.requested).isEqualTo(2);
    }

    private static final class SubscriptionProbe implements Flow.Subscription {
        long requested;
        boolean cancelled;
        @Override public void request(long count) { requested += count; }
        @Override public void cancel() { cancelled = true; }
    }
}
