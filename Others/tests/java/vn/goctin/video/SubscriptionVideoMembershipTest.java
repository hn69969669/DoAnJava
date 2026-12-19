package vn.goctin.video;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.goctin.video.youtube.YouTubeClient;
import vn.goctin.video.youtube.YouTubeOAuth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SubscriptionVideoMembershipTest {
    @Test void replacesOneSubscriptionInPlaceWithoutRefetchingRetainedChannel() throws Exception {
        var first = "UCabcdefghijklmnopqrstuv";
        var retained = "UC1234567890123456789012";
        var added = "UCzyxwvutsrqponmlkjihgfe";
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        when(oauth.configured()).thenReturn(true);
        when(oauth.accessToken()).thenReturn("fixture-only");
        when(oauth.subscriptions("fixture-only")).thenReturn(List.of(first, retained), List.of(retained, added));
        when(client.fetchSubscribed(first, List.of(), "fixture-only")).thenReturn(snapshot(first, "video000001"));
        when(client.fetchSubscribed(retained, List.of(), "fixture-only")).thenReturn(snapshot(retained, "video000002"));
        when(client.fetchSubscribed(added, List.of(), "fixture-only")).thenReturn(snapshot(added, "video000003"));

        var subscriptionVideoFeed = new SubscriptionVideoFeed(oauth, client);
        subscriptionVideoFeed.refresh();
        assertThat(subscriptionVideoFeed.list().clips()).extracting(SubscriptionVideoFeed.Clip::channel).containsExactly(first, retained);
        assertThat(subscriptionVideoFeed.list().channels()).isEqualTo(2);

        // Same total count: passing requires the actual members to change.
        subscriptionVideoFeed.refresh();
        assertThat(subscriptionVideoFeed.list().clips()).extracting(SubscriptionVideoFeed.Clip::id)
            .containsExactly("video000002", "video000003");
        assertThat(subscriptionVideoFeed.list().clips()).extracting(SubscriptionVideoFeed.Clip::channel).containsExactly(retained, added);
        assertThat(subscriptionVideoFeed.list().channels()).isEqualTo(2);
        assertThat(subscriptionVideoFeed.list().loading()).isFalse();
        verify(client).fetchSubscribed(retained, List.of(), "fixture-only");
    }

    private static YouTubeClient.Snapshot snapshot(String channel, String videoId) {
        var clip = new YouTubeClient.Video(videoId, "Tiêu đề thử", null, Instant.EPOCH, null, "PT2M", null);
        return new YouTubeClient.Snapshot(channel, "Kênh thử", List.of(clip), List.of());
    }
}
