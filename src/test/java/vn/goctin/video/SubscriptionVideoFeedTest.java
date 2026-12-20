package vn.goctin.video;

import static org.mockito.ArgumentMatchers.anyString;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import vn.goctin.video.youtube.YouTubeClient;
import vn.goctin.video.youtube.YouTubeOAuth;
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
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.owner(anyString())).thenReturn(new YouTubeOAuth.Owner("UC0000000000000000000001", "Thử"));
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

    @Test void listsEveryChannelEvenBeforeItsClipsAreLoadedAndRotatesBatches() throws Exception {
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        var ids = java.util.stream.IntStream.rangeClosed(1, 12).mapToObj(i -> "UC%022d".formatted(i)).toList();
        when(oauth.configured()).thenReturn(true);
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.owner(anyString())).thenReturn(new YouTubeOAuth.Owner("UC0000000000000000000001", "Thử"));
        when(oauth.accessToken()).thenReturn("fixture");
        when(oauth.subscriptions("fixture")).thenReturn(ids);
        when(oauth.subscriptionTitles()).thenReturn(java.util.Map.of(ids.getLast(), "Kênh mới"));
        when(client.fetchSubscribed(anyString(), eq(List.of()), eq("fixture"))).thenAnswer(call ->
                new YouTubeClient.Snapshot(call.getArgument(0), "Kênh chưa có video", List.of(), List.of()));

        var feed = new SubscriptionVideoFeed(oauth, client);
        feed.refresh();
        assertThat(feed.list().channelOptions()).extracting(SubscriptionVideoFeed.ChannelOption::id)
                .containsExactlyElementsOf(ids);
        assertThat(feed.list().channelOptions().getLast().title()).isEqualTo("Kênh mới");
        assertThat(feed.list().channelOptions().getFirst().title()).isEqualTo("Kênh chưa có video");
        assertThat(feed.list().channels()).isEqualTo(12);
        assertThat(feed.list().getProcessed()).isEqualTo(10);
        assertThat(feed.list().getPending()).isEqualTo(2);
        assertThat(feed.list().getWithVideos()).isZero();
        assertThat(feed.list().channelOptions()).filteredOn(SubscriptionVideoFeed.ChannelOption::pending).hasSize(2);
        assertThat(feed.list().clips()).isEmpty();
        assertThat(feed.list().message()).contains("2 kênh");
        verify(client, times(10)).fetchSubscribed(anyString(), eq(List.of()), eq("fixture"));
        feed.refresh();
        verify(client, times(12)).fetchSubscribed(anyString(), eq(List.of()), eq("fixture"));
        assertThat(feed.list().channelOptions()).noneMatch(SubscriptionVideoFeed.ChannelOption::pending);
        assertThat(feed.list().message()).isEmpty();
    }

    @Test void disconnectRetiresInFlightResultsAndCoalescesManualRefreshes() throws Exception {
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var channel = "UCabcdefghijklmnopqrstuv";
        when(oauth.configured()).thenReturn(true);
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.owner(anyString())).thenReturn(new YouTubeOAuth.Owner("UC0000000000000000000001", "Thử"));
        when(oauth.accessToken()).thenReturn("old");
        when(oauth.subscriptions("old")).thenReturn(List.of(channel));
        when(client.fetchSubscribed(channel, List.of(), "old")).thenAnswer(call -> {
            entered.countDown();
            if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("UI waited for Google");
            var clip = new YouTubeClient.Video("12345678901", "Tin cũ", null, Instant.EPOCH, null, "PT2M", null);
            return new YouTubeClient.Snapshot(channel, "Kênh cũ", List.of(clip), List.of());
        });
        var feed = new SubscriptionVideoFeed(oauth, client);
        var worker = Thread.startVirtualThread(feed::refresh);
        try {
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(feed.list().channels()).isEqualTo(1);
            assertThat(feed.requestRefresh()).contains("Đang cập nhật");
            feed.requestRefresh();
            when(oauth.configured()).thenReturn(false);
            feed.connectionChanged();
            assertThat(feed.list().channelOptions()).isEmpty();
            assertThat(feed.list().loading()).isFalse();
        } finally {
            release.countDown();
            worker.join(5000);
        }
        assertThat(worker.isAlive()).isFalse();
        verify(oauth, times(1)).accessToken();
        assertThat(feed.list().clips()).isEmpty();
        assertThat(feed.list().channels()).isZero();
    }

    @Test void stopsNetworkCallsDuringBackoffThenStartsFreshForNextAccount() throws Exception {
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        // Use a real provider failure; subclass-based Mockito cannot mock the final class.
        var constructor = YouTubeOAuth.Failure.class.getDeclaredConstructor(String.class, boolean.class, Long.class);
        constructor.setAccessible(true);
        var failure = constructor.newInstance("Thử lại sau", false, 1800L);
        when(oauth.configured()).thenReturn(true);
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.owner(anyString())).thenReturn(new YouTubeOAuth.Owner("UC0000000000000000000001", "Thử"));
        when(oauth.accessToken()).thenThrow(failure).thenReturn("new");
        when(oauth.subscriptions("new")).thenReturn(List.of());
        var feed = new SubscriptionVideoFeed(oauth, client);
        feed.refresh();
        feed.requestRefresh();
        feed.refresh();
        verify(oauth, times(1)).accessToken();
        assertThat(feed.list().message()).startsWith("Thử lại sau").contains("tự thử lại");
        feed.connectionChanged();
        verify(oauth, timeout(5000)).subscriptions("new");
        verifyNoInteractions(client);
    }
}
