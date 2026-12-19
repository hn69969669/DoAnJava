package vn.goctin.source;

import com.rometools.rome.io.SyndFeedInput;
import org.jdom2.input.SAXBuilder;
import org.jsoup.Jsoup;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.text.Normalizer;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import java.util.zip.GZIPInputStream;

@Component
class RssReader {
    private static final int LIMIT = 2 * 1024 * 1024;
    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4)).followRedirects(HttpClient.Redirect.NEVER).build();

    record Item(String key, String feedId, String url, String title, String excerpt, String author, Instant date, String cover) {
        Item(String key, String feedId, String url, String title, String excerpt, String author, Instant date) {
            this(key, feedId, url, title, excerpt, author, date, null);
        }
    }
    record Batch(List<Item> items, int skipped, int received) {}

    Batch fetch(FeedCatalog.Entry entry) throws IOException, InterruptedException {
        if (entry.fixture() != null) {
            try (var file = new ClassPathResource("demo/rss/" + entry.fixture()).getInputStream()) {
                return parse(file.readNBytes(LIMIT + 1));
            }
        }
        var request = HttpRequest.newBuilder(entry.url()).timeout(Duration.ofSeconds(10))
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.1")
            .header("Accept-Encoding", "gzip, identity")
            .header("User-Agent", "GocTin/0.1 (ung dung hoc tap)").GET().build();
        var transfer = client.sendAsync(request, info -> new LimitedBody());
        try {
            var response = transfer.get(12, TimeUnit.SECONDS);
            if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode() + " (không theo chuyển hướng).");
            return decode(response.body(), response.headers().firstValue("Content-Encoding").orElse("identity"));
        } catch (InterruptedException e) {
            transfer.cancel(true);
            throw e;
        } catch (TimeoutException e) {
            transfer.cancel(true);
            throw new IOException("Hết thời gian tải RSS.", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof HttpTimeoutException) throw new IOException("Hết thời gian tải RSS.", cause);
            if (cause instanceof IOException io && "RSS vượt giới hạn 2 MiB.".equals(io.getMessage())) throw io;
            throw new IOException("Không tải được RSS (" + cause.getClass().getSimpleName() + ").", cause);
        }
    }

    Batch decode(byte[] body, String encoding) throws IOException {
        return switch (encoding.strip().toLowerCase(Locale.ROOT)) {
            case "", "identity" -> parse(body);
            case "gzip" -> {
                byte[] expanded;
                try (var input = new GZIPInputStream(new ByteArrayInputStream(body))) {
                    expanded = input.readNBytes(LIMIT + 1);
                } catch (IOException e) {
                    throw new IOException("Không giải nén được RSS gzip.", e);
                }
                yield parse(expanded);
            }
            default -> throw new IOException("Kiểu nén RSS không được hỗ trợ.");
        };
    }

    Batch parse(byte[] data) throws IOException {
        if (data.length > LIMIT) throw new IOException("RSS vượt giới hạn 2 MiB.");
        try {
            var xml = new SAXBuilder();
            xml.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            xml.setFeature("http://xml.org/sax/features/external-general-entities", false);
            xml.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            var document = xml.build(new ByteArrayInputStream(data));
            var channel = document.getRootElement().getChild("channel");
            // RSS uses RFC 822 offsets. Some publishers send +07:00 instead of +0700.
            if (channel != null) for (var item : channel.getChildren("item")) {
                var date = item.getChild("pubDate");
                if (date != null) date.setText(date.getTextTrim().replaceFirst("([+-][0-9]{2}):([0-9]{2})$", "$1$2"));
            }
            var feed = new SyndFeedInput().build(document);
            var valid = new ArrayList<Item>();
            for (var entry : feed.getEntries()) {
                var url = webUrl(entry.getLink());
                var title = plain(entry.getTitle(), 600);
                var description = entry.getDescription() == null ? null : entry.getDescription().getValue();
                var fragment = Jsoup.parseBodyFragment(description == null ? "" : description);
                if (url != null && "nhandan.vn".equals(url.getHost())) fragment.select("div > ul").remove();
                var excerpt = plain(fragment.body().html(), 1500);
                var cover = ArticlePage.imageUrl(fragment.selectFirst("img"));
                if (url == null || (title == null && excerpt == null)) continue;
                String guid = entry.getUri();
                if (guid != null && (guid.isBlank() || guid.length() > 2048)) guid = null;
                var date = entry.getPublishedDate();
                valid.add(new Item(urlKey(url), guid, entry.getLink().strip(), title, excerpt,
                    plain(entry.getAuthor(), 300), date == null ? null : date.toInstant(), cover));
            }
            int total = feed.getEntries().size();
            return new Batch(List.copyOf(valid), total - valid.size(), total);
        } catch (Exception e) {
            throw new IOException("Nguồn không phải RSS/Atom XML đọc được.", e);
        }
    }

    static URI webUrl(String value) {
        if (value == null || value.length() > 2048) return null;
        try {
            var uri = URI.create(value.strip());
            return uri.getHost() != null && uri.getRawUserInfo() == null
                && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) ? uri : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static String urlKey(URI uri) {
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        int port = uri.getPort();
        String path = uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        String query = uri.getRawQuery();
        if (query != null) {
            query = String.join("&", Arrays.stream(query.split("&", -1)).filter(part -> {
                String key = part.split("=", 2)[0].toLowerCase(Locale.ROOT);
                return !key.startsWith("utm_") && !Set.of("fbclid", "gclid").contains(key);
            }).toList());
        }
        String canonical = scheme + "://" + uri.getHost().toLowerCase(Locale.ROOT)
            + ((port == -1 || port == (scheme.equals("https") ? 443 : 80)) ? "" : ":" + port)
            + path + ((query == null || query.isEmpty()) ? "" : "?" + query);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(("NEWS:" + canonical).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String plain(String value, int limit) {
        if (value == null) return null;
        var text = Normalizer.normalize(Jsoup.parse(value).text(), Normalizer.Form.NFC).strip();
        if (text.isEmpty()) return null;
        if (text.length() <= limit) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(limit - 1)) ? limit - 1 : limit);
    }

    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;
        @Override public CompletionStage<byte[]> getBody() { return result; }
        @Override public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }
        @Override public void onNext(List<ByteBuffer> buffers) {
            for (var buffer : buffers) {
                if (buffer.remaining() > LIMIT - bytes.size()) {
                    subscription.cancel();
                    result.completeExceptionally(new IOException("RSS vượt giới hạn 2 MiB."));
                    return;
                }
                var chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                bytes.writeBytes(chunk);
            }
            subscription.request(1);
        }
        @Override public void onError(Throwable error) { result.completeExceptionally(error); }
        @Override public void onComplete() { result.complete(bytes.toByteArray()); }
    }
}
