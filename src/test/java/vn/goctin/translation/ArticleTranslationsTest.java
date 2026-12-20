package vn.goctin.translation;

import com.sun.net.httpserver.HttpServer;
import vn.goctin.content.ContentItem;
import vn.goctin.content.ContentRepository;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ArticleTranslationsTest {
    private static final String LOCAL = "http://127.0.0.1:5000/translate";
    private static final TranslationSettings.Connection CONNECTION =
        new TranslationSettings(true, "libretranslate", null, LOCAL, null).connection(false);

    @Test void explicitOptInAndDemoOverrideAndSafeCredentials() {
        var settings = new TranslationSettings(true, "google", "test-key", null, null);
        assertThat(settings.connection(false).endpoint()).isEqualTo(TranslationSettings.GOOGLE_URL);
        assertThat(settings.connection(true)).isNull();
        assertThat(new TranslationSettings(false, "google", "test-key", null, null).connection(false)).isNull();
        assertThat(new TranslationSettings(true, "google", "", null, null).connection(false)).isNull();
        assertThat(new TranslationSettings(true, "google", "line\nbreak", null, null).connection(false)).isNull();
        assertThat(settings.toString()).doesNotContain("test-key");
        assertThat(settings.connection(false).toString()).doesNotContain("test-key");
        assertThat(TranslationSettings.libreEndpoint(LOCAL)).isEqualTo(URI.create(LOCAL));
        assertThat(TranslationSettings.libreEndpoint("http://[::1]:5000/translate")).isNotNull();
        assertThat(TranslationSettings.libreEndpoint("https://translate.example.org/path/translate")).isNotNull();
        assertThat(TranslationSettings.libreEndpoint("http://translate.example.org/translate")).isNull();
        assertThat(TranslationSettings.libreEndpoint("https://name:secret@x.example/translate")).isNull();
        assertThat(TranslationSettings.libreEndpoint("https://x.example/translate?key=secret")).isNull();
        assertThat(TranslationSettings.libreEndpoint("https://x.example/translate#part")).isNull();
        assertThat(TranslationSettings.libreEndpoint("https://x.example/anything")).isNull();
    }

    @Test void sendsOnlyPlainTextFieldsToOptedInLibreAndNeverFollowsRedirect() throws Exception {
        var payload = new AtomicReference<String>();
        var hits = new AtomicInteger();
        var json = JsonMapper.builder().build();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/translate", exchange -> {
            assertThat(exchange.getRequestMethod()).isEqualTo("POST");
            payload.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (hits.incrementAndGet() > 1) {
                exchange.getResponseHeaders().set("Location", "/leak");
                exchange.sendResponseHeaders(302, -1);
            } else {
                byte[] output = "{\"translatedText\":[\"Tiêu đề\",\"Tóm tắt\"]}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, output.length);
                exchange.getResponseBody().write(output);
            }
            exchange.close();
        });
        var leak = new AtomicInteger();
        server.createContext("/leak", exchange -> {
            leak.incrementAndGet();
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/translate";
            var settings = new TranslationSettings(true, "libretranslate", null, url, "test-key");
            var client = new TranslationClient(json);
            var connection = settings.connection(false);
            assertThat(client.translate(connection, List.of("Headline", "An excerpt")))
                .containsExactly("Tiêu đề", "Tóm tắt");
            var request = json.readTree(payload.get());
            assertThat(request.path("q").get(0).asString()).isEqualTo("Headline");
            assertThat(request.path("q").get(1).asString()).isEqualTo("An excerpt");
            assertThat(request.path("source").asString()).isEqualTo("en");
            assertThat(request.path("target").asString()).isEqualTo("vi");
            assertThat(request.path("format").asString()).isEqualTo("text");
            assertThat(request.path("api_key").asString()).isEqualTo("test-key");
            assertThat(request.size()).isEqualTo(5);
            assertThatThrownBy(() -> client.translate(connection, List.of("Another"))).isInstanceOf(IOException.class);
            assertThat(leak).hasValue(0);
        } finally {
            server.stop(0);
        }
    }

    @Test void parsesGoogleResponsesAndRejectsPartialOrNonTextOutput() throws Exception {
        var json = JsonMapper.builder().build();
        assertThat(TranslationClient.readResult(json.readTree("""
            {"data":{"translations":[{"translatedText":"Một &amp; hai"},{"translatedText":"Tóm tắt"}]}}
            """), 2, true)).containsExactly("Một & hai", "Tóm tắt");
        assertThat(TranslationClient.readResult(json.readTree("{\"translatedText\":\"Xin chào\"}"), 1, false))
            .containsExactly("Xin chào");
        assertThatThrownBy(() -> TranslationClient.readResult(json.readTree("{\"translatedText\":[\"Một\"]}"), 2, false))
            .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> TranslationClient.readResult(json.readTree("{\"translatedText\":[false]}"), 1, false))
            .isInstanceOf(IOException.class);
    }

    @Test void servesCacheEvenAtDailyLimitAndNeverInventsMissingSummary() throws Exception {
        var client = mock(TranslationClient.class);
        when(client.translate(eq(CONNECTION), anyList())).thenReturn(List.of("Đã dịch"));
        var service = new ArticleTranslations(CONNECTION, client, Clock.systemUTC());
        var first = article("First", null);
        assertThat(service.translate(first)).isEqualTo(new ArticleTranslations.Result("Đã dịch", ""));
        for (int i = 1; i < ArticleTranslations.DAILY_LIMIT; i++) service.translate(article("Other " + i, null));
        assertThat(service.translate(first).title()).isEqualTo("Đã dịch");
        assertThatThrownBy(() -> service.translate(article("Over limit", null)))
            .isInstanceOfSatisfying(ArticleTranslations.Unavailable.class,
                e -> assertThat(e.problem).isEqualTo(ArticleTranslations.Problem.LIMIT));
        verify(client, times(ArticleTranslations.DAILY_LIMIT)).translate(eq(CONNECTION), anyList());
        verify(client, times(1)).translate(CONNECTION, List.of("First"));
    }

    @Test void unicodeLimitDoesNotSplitSurrogateAndProviderErrorIsNotEchoed() throws Exception {
        var client = mock(TranslationClient.class);
        when(client.translate(eq(CONNECTION), anyList())).thenThrow(new IOException("private API key"));
        var service = new ArticleTranslations(CONNECTION, client, Clock.systemUTC());
        String emoji = "📚";
        assertThatThrownBy(() -> service.translate(article(emoji.repeat(301), "body".repeat(1000))))
            .isInstanceOf(ArticleTranslations.Unavailable.class)
            .hasMessageNotContaining("private API key");
        verify(client).translate(CONNECTION, List.of(emoji.repeat(300), "body".repeat(500)));
    }

    @Test void controllerRequiresEnglishRssRecordAndDisabledReturnsSafeJson() {
        var repository = mock(ContentRepository.class);
        var client = mock(TranslationClient.class);
        var service = new ArticleTranslations(null, client, Clock.systemUTC());
        var endpoint = new ArticleTranslationController(repository, service);
        var vietnamese = article("Tiếng Việt", null);
        when(vietnamese.getLanguage()).thenReturn("vi");
        var english = article("English", null);
        when(english.getLanguage()).thenReturn("en");
        when(repository.findByIdAndPlatformAndAvailableTrue(1, "NEWS")).thenReturn(Optional.of(vietnamese));
        when(repository.findByIdAndPlatformAndAvailableTrue(2, "NEWS")).thenReturn(Optional.of(english));
        assertThat(endpoint.translate(1).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(endpoint.translate(99).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(endpoint.translate(2).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(endpoint.translate(2).getHeaders().getCacheControl()).isEqualTo("no-store");
        verifyNoInteractions(client);
    }

    private static ContentItem article(String title, String summary) {
        var item = mock(ContentItem.class);
        when(item.getTitle()).thenReturn(title);
        when(item.getExcerpt()).thenReturn(summary);
        return item;
    }
}
