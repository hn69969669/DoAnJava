package vn.goctin.video.youtube;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Base64;

import static vn.goctin.video.youtube.OAuthFixture.query;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YouTubeEnrollmentTest {
    private static final String SESSION = "fixture-session";
    private static final int PORT = 18081;
    private static final String CODE = "4/0AValid";
    private final TestClock clock = new TestClock();
    private final OAuthFixture fixture = new OAuthFixture();
    private final YouTubeOAuth oauth = new YouTubeOAuth(new ObjectMapper(), fixture, clock, fixture);

    @Test void pkceBindsTheRedirectAndTokenExchangeToTheSameVerifier() throws Exception {
        var client = YouTubeEnrollment.desktop(new ObjectMapper(), OAuthFixture.CLIENT);
        var pending = new YouTubeEnrollment(client, SESSION, PORT, clock.instant());
        var authorization = query(pending.authorizationUri());
        var exchange = query(URI.create("http://127.0.0.1/?" + pending.exchangeBody(CODE, PORT, clock.instant())));
        assertThat(exchange).containsEntry("code", CODE).containsEntry("grant_type", "authorization_code")
                .containsEntry("redirect_uri", authorization.get("redirect_uri"));
        var digest = MessageDigest.getInstance("SHA-256").digest(exchange.get("code_verifier").getBytes(UTF_8));
        assertThat(Base64.getUrlEncoder().withoutPadding().encodeToString(digest))
                .isEqualTo(authorization.get("code_challenge"));
    }

    @Test void requiresReadOnlyGoogleConsentAndRestoresOnlyTheSavedGrant() throws Exception {
        URI uri = oauth.begin(OAuthFixture.CLIENT, SESSION, PORT);
        assertThat(uri.getScheme()).isEqualTo("https");
        assertThat(uri.getHost()).isEqualTo("accounts.google.com");
        assertThat(uri.toString()).doesNotContain("test-secret", "fixture-access", "code_verifier");
        var fields = query(uri);
        assertThat(fields).containsEntry("redirect_uri", "http://127.0.0.1:18081/videos/oauth/callback")
                .containsEntry("scope", YouTubeOAuth.READ_ONLY).containsEntry("response_type", "code")
                .containsEntry("access_type", "offline").containsEntry("code_challenge_method", "S256");
        assertThat(fields.get("code_challenge")).matches("[A-Za-z0-9_-]{43}");
        String state = fields.get("state");
        assertThat(state).isNotBlank().doesNotContain(SESSION);
        assertThat(oauth.configured()).isFalse();
        assertThat(fixture.load()).isNull();

        oauth.complete(state, CODE, SESSION, PORT);
        assertThat(oauth.configured()).isTrue();
        assertThat(new String(fixture.load(), UTF_8)).doesNotContain("fixture-access", CODE);
        var reopened = new YouTubeOAuth(new ObjectMapper(), fixture, clock, fixture);
        assertThat(reopened.configured()).isTrue();
        assertThat(reopened.accessToken()).isEqualTo("fixture-access");
        int exchanges = fixture.exchanges;
        assertRejected(state, SESSION, PORT);
        assertThat(fixture.exchanges).isEqualTo(exchanges);
        reopened.disconnect();
        assertThat(reopened.configured()).isFalse();
        assertThat(fixture.load()).isNull();
        assertThat(oauth.currentConnection()).isFalse();
        assertThatThrownBy(oauth::accessToken).hasMessageContaining("hồ sơ khác");
    }

    @Test void wrongSessionStatePortCancellationAndExpiryNeverReachGoogle() throws Exception {
        assertRejected(begin(), "different-browser", PORT);
        String state = begin();
        assertRejected((state.startsWith("a") ? "b" : "a") + state.substring(1), SESSION, PORT);
        assertRejected(begin(), SESSION, PORT + 1);
        var cancelled = begin();
        oauth.cancel(cancelled, SESSION);
        assertRejected(cancelled, SESSION, PORT);
        var expired = begin();
        clock.now = clock.now.plusSeconds(300);
        assertRejected(expired, SESSION, PORT);
        assertThat(fixture.exchanges).isZero();
        assertThat(oauth.configured()).isFalse();
        assertThat(fixture.load()).isNull();
    }

    @Test void rejectsWebClientAndUnusableGrantsWithoutOverwritingStorage() throws Exception {
        assertThatThrownBy(() -> oauth.begin(OAuthFixture.CLIENT.replace("installed", "web"), SESSION, PORT))
                .isInstanceOf(YouTubeOAuth.Failure.class).hasMessageNotContaining("test-secret");
        for (var response : new String[]{
                OAuthFixture.GRANT.replace("youtube.readonly", "youtube.force-ssl"),
                OAuthFixture.GRANT.replace("fixture-refresh", ""),
                "{\"error\":\"test-secret\"}", "not-json: fixture-access"}) {
            fixture.grant = response;
            assertRejected(begin(), SESSION, PORT);
            assertThat(oauth.configured()).isFalse();
            assertThat(fixture.load()).isNull();
        }
    }

    @Test void legacyCredentialsAreOptInAndSurviveDisconnectOnlyInTheOldVault() throws Exception {
        fixture.legacy = """
                {"client_id":"123-secret.apps.googleusercontent.com","client_secret":"test-secret",
                 "refresh_token":"fixture-refresh"}
                """.getBytes(UTF_8);
        assertThat(oauth.legacyAvailable()).isTrue();
        assertThat(oauth.configured()).isFalse();
        oauth.useLegacy();
        assertThat(oauth.configured()).isTrue();
        oauth.disconnect();
        assertThat(fixture.load()).isNull();
        var reopened = new YouTubeOAuth(new ObjectMapper(), fixture, clock, fixture);
        assertThat(reopened.configured()).isFalse();
        assertThat(reopened.legacyAvailable()).isTrue();
    }

    @Test void nonLocalServerAndDemoIgnoreEvenCompleteEnvironmentCredentials() {
        var env = new MockEnvironment().withProperty("server.address", "0.0.0.0")
                .withProperty("GOCTIN_YOUTUBE_SYNC_ENABLED", "true")
                .withProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_ID", "fixture.apps.googleusercontent.com")
                .withProperty("GOCTIN_YOUTUBE_OAUTH_CLIENT_SECRET", "test-secret")
                .withProperty("GOCTIN_YOUTUBE_OAUTH_REFRESH_TOKEN", "fixture-refresh");
        var nonLocal = new YouTubeOAuth(new ObjectMapper(), env);
        assertThat(nonLocal.configured()).isFalse();
        assertThat(nonLocal.editable()).isFalse();
        env.setActiveProfiles("demo");
        env.setProperty("server.address", "127.0.0.1");
        var demo = new YouTubeOAuth(new ObjectMapper(), env);
        assertThat(demo.configured()).isFalse();
        assertThat(demo.editable()).isFalse();
    }

    private String begin() throws Exception {
        return query(oauth.begin(OAuthFixture.CLIENT, SESSION, PORT)).get("state");
    }

    private void assertRejected(String state, String session, int port) {
        assertThatThrownBy(() -> oauth.complete(state, CODE, session, port))
                .isInstanceOf(YouTubeOAuth.Failure.class)
                .hasMessageNotContaining("test-secret").hasMessageNotContaining("fixture-access")
                .hasMessageNotContaining("fixture-refresh").hasMessageNotContaining(CODE);
    }

    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-10-08T08:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }
}
