package vn.goctin.video;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import vn.goctin.reader.ReaderProfileRepository;
import vn.goctin.reader.ReaderRules;
import vn.goctin.video.youtube.YouTubeClient;
import vn.goctin.video.youtube.YouTubeOAuth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class VideoChoiceRestartTest {
    private static final String VIDEO = "video000001";
    private static final String CHANNEL = "UCabcdefghijklmnopqrstuv";
    private static final String OWNER = "UC0000000000000000000001";

    private VideoChoices open(Path db) throws Exception {
        var source = new DriverManagerDataSource("jdbc:h2:file:" + db.toAbsolutePath(), "sa", "");
        Flyway.configure().dataSource(source).load().migrate();
        var jdbc = JdbcClient.create(source);
        var oauth = mock(YouTubeOAuth.class);
        var client = mock(YouTubeClient.class);
        when(oauth.configured()).thenReturn(true);
        when(oauth.currentConnection()).thenReturn(true);
        when(oauth.accessToken()).thenReturn("stub");
        when(oauth.owner("stub")).thenReturn(new YouTubeOAuth.Owner(OWNER, "Kênh thử"));
        when(oauth.subscriptions("stub")).thenReturn(List.of(CHANNEL));
        var clip = new YouTubeClient.Video(VIDEO, "Tin", null, Instant.EPOCH, null, null, null);
        when(client.fetchSubscribed(CHANNEL, List.of(), "stub"))
            .thenReturn(new YouTubeClient.Snapshot(CHANNEL, "Thử", List.of(clip), List.of()));
        var feed = new SubscriptionVideoFeed(oauth, client);
        feed.refresh();
        return new VideoChoices(feed, new VideoChoiceRepository(jdbc), mock(ReaderProfileRepository.class),
            mock(ReaderRules.class), new TransactionTemplate(new DataSourceTransactionManager(source)));
    }

    @Test void restoresBothFlagsWithoutReimportingAnExplicitRemoval(@TempDir Path directory) throws Exception {
        var file = directory.resolve("profile");
        var original = open(file);
        var old = original.page("new", "", "", 6, Set.of()).ticket();
        original.restore(old, List.of(VIDEO), List.of(VIDEO));
        var other = open(directory.resolve("second"));
        assertThat(other.page("hidden", "", "", 6, Set.of()).rows()).isEmpty();
        var reopened = open(file);
        assertThatThrownBy(() -> reopened.change(old, VIDEO, "show")).isInstanceOf(VideoChoices.StaleConnection.class);
        var list = reopened.page("hidden", "", "", 6, Set.of());
        assertThat(list.rows().getFirst().later()).isTrue();
        reopened.change(list.ticket(), VIDEO, "show");
        reopened.change(list.ticket(), VIDEO, "remove");
        var last = open(file);
        var ticket = last.page("new", "", "", 6, Set.of()).ticket();
        assertThat(last.restore(ticket, List.of(VIDEO), List.of(VIDEO)).existing()).isOne();
        assertThat(last.page("later", "", "", 6, Set.of()).rows()).isEmpty();
        assertThat(last.page("hidden", "", "", 6, Set.of()).rows()).isEmpty();
    }
}
