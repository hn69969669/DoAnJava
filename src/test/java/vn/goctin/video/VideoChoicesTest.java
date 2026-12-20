package vn.goctin.video;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.goctin.video.youtube.YouTubeOAuth;
import vn.goctin.video.youtube.YouTubeClient;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:video-choices;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class VideoChoicesTest {
    @Autowired VideoChoices choices;
    @Autowired SubscriptionVideoFeed feed;
    @MockitoBean YouTubeOAuth oauth;
    @MockitoBean YouTubeClient client;

    private static final String CHANNEL = "UCabcdefghijklmnopqrstuv";
    private static final String ID = "video000001";
    private static final String A = "UC0000000000000000000001", B = "UC0000000000000000000002";

    private String login(String owner) throws Exception {
        when(oauth.owner("stub")).thenReturn(new YouTubeOAuth.Owner(owner, "Test"));
        feed.refresh();
        return feed.verified().ticket();
    }

    @Test void sameSubscriptionNeverLetsAnotherAccountRestoreOrChangeMyChoices() throws Exception {
        when(oauth.configured()).thenReturn(true);
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.accessToken()).thenReturn("stub");
        when(oauth.subscriptions("stub")).thenReturn(List.of(CHANNEL));
        var video = new YouTubeClient.Video(ID, "Thử", null, Instant.EPOCH, null, "PT2M", null);
        when(client.fetchSubscribed(CHANNEL, List.of(), "stub"))
            .thenReturn(new YouTubeClient.Snapshot(CHANNEL, "Kênh thử", List.of(video), List.of()));
        var first = login(A);
        assertThat(choices.preview(first, List.of(ID, "missing0001"), List.of(ID)).unknown()).isOne();
        assertThat(choices.restore(first, List.of(ID), List.of(ID)).rows()).hasSize(1);
        assertThat(choices.page("hidden","","",24,Set.of()).rows().getFirst().later()).isTrue();
        choices.change(first, ID, "show");
        assertThat(choices.page("later","","",24,Set.of()).total()).isOne();
        var second = login(B);
        assertThat(choices.page("later","","",24,Set.of()).total()).isZero();
        assertThatThrownBy(() -> choices.change(first, ID, "save")).isInstanceOf(VideoChoices.StaleConnection.class);
        assertThatThrownBy(() -> choices.restore(first, List.of(ID), List.of())).isInstanceOf(VideoChoices.StaleConnection.class);
        assertThatThrownBy(() -> choices.change(second, "unknown0000", "hide")).isInstanceOf(VideoChoices.StaleConnection.class);
        var back = login(A);
        assertThat(back).isNotEqualTo(first);
        assertThat(choices.page("later","","",24,Set.of()).total()).isOne();
        choices.change(back, ID, "remove");
        assertThat(choices.restore(back, List.of(ID), List.of(ID)).existing()).isOne();
        assertThat(choices.page("later","","",24,Set.of()).total()).isZero();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var save = pool.submit(() -> choices.change(back, ID, "save"));
            var hide = pool.submit(() -> choices.change(back, ID, "hide"));
            save.get(10, TimeUnit.SECONDS);
            hide.get(10, TimeUnit.SECONDS);
        }
        assertThat(choices.page("hidden","","",24,Set.of()).rows().getFirst().later()).isTrue();
        when(oauth.configured()).thenReturn(false);
        feed.connectionChanged();
        assertThat(choices.page("hidden","","",24,Set.of()).total()).isZero();
        assertThatThrownBy(() -> choices.change(back, ID, "show")).isInstanceOf(VideoChoices.StaleConnection.class);
    }
}
