package vn.goctin.translation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
class TranslationClient {
    static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private final ObjectMapper json;

    TranslationClient(ObjectMapper json) {
        this.json = json;
    }

    List<String> translate(TranslationSettings.Connection connection, List<String> input) throws IOException {
        var request = Jsoup.connect(connection.endpoint().toASCIIString()).userAgent("GocTin/0.1")
            .method(Connection.Method.POST).timeout(8000).maxBodySize(MAX_RESPONSE_BYTES)
            .followRedirects(false).ignoreContentType(true).ignoreHttpErrors(true)
            .header("Accept", "application/json").header("Content-Type", "application/json; charset=UTF-8");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("q", input);
        body.put("source", "en");
        body.put("target", "vi");
        body.put("format", "text");
        boolean google = connection.provider() == TranslationSettings.Provider.GOOGLE;
        if (google) request.header("X-Goog-Api-Key", connection.credential());
        else if (!connection.credential().isEmpty()) body.put("api_key", connection.credential());

        var response = request.requestBody(json.writeValueAsString(body)).execute();
        if (response.statusCode() != 200 || response.contentType() == null
                || !response.contentType().split(";", 2)[0].strip().toLowerCase(Locale.ROOT).equals("application/json")) {
            throw new IOException("Translation provider response rejected");
        }
        byte[] bytes = response.bodyAsBytes();
        if (bytes.length >= MAX_RESPONSE_BYTES) throw new IOException("Translation provider response too large");
        return readResult(json.readTree(bytes), input.size(), google);
    }

    static List<String> readResult(JsonNode root, int size, boolean google) throws IOException {
        JsonNode result = google ? root.path("data").path("translations") : root.path("translatedText");
        if (!google && size == 1 && result.isString()) return List.of(text(result, false));
        if (!result.isArray() || result.size() != size) throw new IOException("Translation provider result mismatch");
        var values = new ArrayList<String>(size);
        for (JsonNode element : result) values.add(text(google ? element.path("translatedText") : element, google));
        return List.copyOf(values);
    }

    private static String text(JsonNode node, boolean google) throws IOException {
        if (!node.isString()) throw new IOException("Translation provider result is not text");
        String result = node.asString().strip();
        if (google) result = Parser.unescapeEntities(result, false);
        if (result.isBlank() || result.length() > 8192) throw new IOException("Translation provider result rejected");
        // This is text, never markup: the browser must use textContent.
        return result;
    }
}
