package vn.goctin.translation;

import java.net.URI;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.translation")
record TranslationSettings(boolean enabled, String provider, String googleApiKey, String url, String apiKey) {
    static final URI GOOGLE_URL = URI.create("https://translation.googleapis.com/language/translate/v2");

    enum Provider { GOOGLE, LIBRETRANSLATE }

    record Connection(Provider provider, URI endpoint, String credential) {
        @Override public String toString() { return "TranslationConnection[" + provider + "]"; }
    }

    Connection connection(boolean demo) {
        if (demo || !enabled) return null;
        String selected = provider == null || provider.isBlank() ? "google" : provider.strip().toLowerCase(Locale.ROOT);
        return switch (selected) {
            case "google" -> {
                String key = credential(googleApiKey);
                yield key == null || key.isEmpty() ? null : new Connection(Provider.GOOGLE, GOOGLE_URL, key);
            }
            case "libretranslate" -> {
                URI uri = libreEndpoint(url);
                String key = credential(apiKey);
                yield uri == null || key == null ? null : new Connection(Provider.LIBRETRANSLATE, uri, key);
            }
            default -> null;
        };
    }

    // Only the process administrator can set the endpoint. The reader never supplies a URL.
    static URI libreEndpoint(String value) {
        if (value == null || value.length() > 2048) return null;
        try {
            URI uri = URI.create(value.strip());
            String host = uri.getHost();
            boolean https = "https".equalsIgnoreCase(uri.getScheme());
            boolean localHttp = "http".equalsIgnoreCase(uri.getScheme())
                && ("127.0.0.1".equals(host) || "[::1]".equals(host));
            if ((!https && !localHttp) || host == null || uri.getPort() == 0 || uri.getPort() > 65535
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || uri.getPath() == null || !uri.getPath().endsWith("/translate")) return null;
            return uri;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String credential(String value) {
        if (value == null || value.isEmpty()) return "";
        if (value.length() > 512) return null;
        String key = value.strip();
        return key.chars().allMatch(c -> c >= 33 && c <= 126) ? key : null;
    }

    @Override public String toString() { return "TranslationSettings[enabled=" + enabled + "]"; }
}
