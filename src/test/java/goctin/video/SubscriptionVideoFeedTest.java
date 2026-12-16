package goctin.video;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import goctin.video.youtube.YouTubeClient;
import goctin.video.youtube.YouTubeOAuth;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SubscriptionVideoFeedTest {
    @Test void neverContactsGoogleWhenPersonalConnectionIsDisabled() {
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        var subscriptionVideoFeed = new SubscriptionVideoFeed(oauth, client);
        subscriptionVideoFeed.refresh();
        assertThat(subscriptionVideoFeed.list().clips()).isEmpty();
        assertThat(subscriptionVideoFeed.list().loading()).isFalse();
        verifyNoInteractions(client);
    }

    @Test void reconcilesSubscriptionsAndReusesFreshResults() throws Exception {
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        when(oauth.configured()).thenReturn(true);
        when(oauth.accessToken()).thenReturn("stub");
        var channel = "UCabcdefghijklmnopqrstuv";
        when(oauth.subscriptions("stub")).thenReturn(List.of(channel), List.of(channel), List.of());
        var clip = new YouTubeClient.Video("12345678901", "Tin mới", null, Instant.EPOCH, null, "PT2M", null);
        when(client.fetchSubscribed(channel, List.of(), "stub")).thenReturn(
            new YouTubeClient.Snapshot(channel, "Kênh thử", List.of(clip), List.of()));
        var subscriptionVideoFeed = new SubscriptionVideoFeed(oauth, client);
        subscriptionVideoFeed.refresh();
        assertThat(subscriptionVideoFeed.list().clips()).extracting(SubscriptionVideoFeed.Clip::id).containsExactly(clip.id());
        subscriptionVideoFeed.refresh();
        verify(client, times(1)).fetchSubscribed(channel, List.of(), "stub");
        subscriptionVideoFeed.refresh();
        assertThat(subscriptionVideoFeed.list().clips()).isEmpty();
        assertThat(subscriptionVideoFeed.list().channels()).isZero();
    }
}
