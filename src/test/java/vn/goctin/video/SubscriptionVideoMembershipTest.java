package vn.goctin.video;

import static org.mockito.ArgumentMatchers.anyString;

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
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.owner(anyString())).thenReturn(new YouTubeOAuth.Owner("UC0000000000000000000001", "Thử"));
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

    @Test void manualChecksMembershipButBoundsVideoWorkAndPreservesIncompleteSnapshot() throws Exception {
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        var clock = mock(java.time.Clock.class);
        var start = Instant.parse("2026-12-20T00:00:00Z");
        when(clock.instant()).thenReturn(start);
        when(oauth.configured()).thenReturn(true);
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.accessToken()).thenReturn("stub");
        when(oauth.owner("stub")).thenReturn(new YouTubeOAuth.Owner("owner", "Thử"));
        var id = "UCabcdefghijklmnopqrstuv";
        var constructor = YouTubeOAuth.Failure.class.getDeclaredConstructor(String.class, boolean.class, Long.class);
        constructor.setAccessible(true);
        var partial = constructor.newInstance("Thiếu trang", false, 1800L);
        when(oauth.subscriptions("stub")).thenReturn(List.of(id), List.of(id), List.of(id), List.of(id))
                .thenThrow(partial).thenReturn(List.of());
        when(client.fetchSubscribed(id, List.of(), "stub"))
                .thenReturn(snapshot(id, "video000001"), snapshot(id, "video000002"));
        var feed = new SubscriptionVideoFeed(oauth, client, clock);
        feed.refresh();
        assertThat(feed.requestRefresh()).contains("Đang kiểm tra");
        awaitIdle(feed);
        assertThat(feed.requestRefresh()).contains("Vừa cập nhật");
        when(clock.instant()).thenReturn(start.plusSeconds(301));
        feed.refresh();
        verify(client).fetchSubscribed(id, List.of(), "stub");
        assertThat(feed.requestRefresh()).contains("Đang kiểm tra");
        awaitIdle(feed);
        verify(client, times(2)).fetchSubscribed(id, List.of(), "stub");
        when(clock.instant()).thenReturn(start.plusSeconds(90000));
        feed.refresh();
        assertThat(feed.list().message()).contains("Thiếu trang");
        assertThat(feed.list().clips()).extracting(SubscriptionVideoFeed.Clip::id).containsExactly("video000002");
        assertThat(feed.requestRefresh()).contains("Chưa gửi");
        when(clock.instant()).thenReturn(start.plusSeconds(91799));
        feed.refresh();
        verify(oauth, times(5)).subscriptions("stub");
        when(clock.instant()).thenReturn(start.plusSeconds(91800));
        assertThat(feed.requestRefresh()).contains("Đang kiểm tra");
        awaitIdle(feed);
        assertThat(feed.list().clips()).isEmpty();
        assertThat(feed.list().channels()).isZero();
    }

    private void awaitIdle(SubscriptionVideoFeed feed) throws Exception {
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        while (feed.list().loading() && System.nanoTime() < end) Thread.sleep(10);
        assertThat(feed.list().loading()).isFalse();
    }

    private static YouTubeClient.Snapshot snapshot(String channel, String videoId) {
        var clip = new YouTubeClient.Video(videoId, "Tiêu đề thử", null, Instant.EPOCH, null, "PT2M", null);
        return new YouTubeClient.Snapshot(channel, "Kênh thử", List.of(clip), List.of());
    }
}
