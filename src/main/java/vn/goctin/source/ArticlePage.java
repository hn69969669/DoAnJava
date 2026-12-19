package vn.goctin.source;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import org.jsoup.nodes.Element;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

@Component
public class ArticlePage {
    private static final Map<String, String> BODIES = Map.of(
        "vnexpress.net", "article.fck_detail",
        "dantri.com.vn", ".singular-content, .article-content, #desktop-in-article",
        "thanhnien.vn", ".detail-content, [data-role=content]",
        "nhandan.vn", ".article__body, .article-body, .article__content"
    );

    static boolean allowed(URI uri) {
        return "https".equals(uri.getScheme()) && uri.getHost() != null && BODIES.containsKey(uri.getHost())
            && uri.getRawUserInfo() == null && uri.getPort() == -1
            && (uri.getPath().endsWith(".html") || uri.getPath().endsWith(".htm"));
    }

    public List<Block> load(String url) throws IOException {
        var uri = URI.create(url);
        if (!allowed(uri)) return List.of();
        var response = Jsoup.connect(uri.toASCIIString()).userAgent("GocTin/0.1")
            .followRedirects(false).timeout(8000).maxBodySize(2 * 1024 * 1024).execute();
        if (response.statusCode() != 200 || response.contentType() == null
                || !response.contentType().startsWith("text/html")) return List.of();
        return extract(response.parse(), uri.getHost());
    }

    public record Block(String kind, String text, String src, String caption) {
        static Block paragraph(String text) { return new Block("p", text, null, null); }
    }

    private static final Set<String> IMAGE_HOSTS = Set.of(
        "i1-vnexpress.vnecdn.net", "i2-vnexpress.vnecdn.net", "i1-sohoa.vnecdn.net",
        "images.thanhnien.vn", "images2.thanhnien.vn", "cdn.nhandan.vn",
        "cdnphoto.dantri.com.vn", "icdn.dantri.com.vn", "dantri.com.vn"
    );

    static String imageUrl(Element image) {
        if (image == null) return null;
        for (var attr : List.of("data-src", "data-original", "data-large-src", "src")) {
            var uri = RssReader.webUrl(image.attr(attr));
            if (allowedImageUri(uri)) return uri.toString();
        }
        return null;
    }

    public static boolean allowedImageUrl(String url) {
        return allowedImageUri(RssReader.webUrl(url));
    }

    private static boolean allowedImageUri(URI uri) {
        return uri != null && "https".equals(uri.getScheme()) && uri.getPort() == -1
                && IMAGE_HOSTS.contains(uri.getHost());
    }

    static List<Block> extract(Document doc, String host) {
        var body = doc.selectFirst(BODIES.get(host));
        if (body == null) return List.of();
        body.select("script, style, aside, nav, iframe, form, noscript, .related-news, .box-tin-lien-quan, "
            + ".article-relate, .sda_middle, .box-tinlienquanv2, [hidden]").remove();
        var blocks = new ArrayList<Block>();
        var lead = doc.selectFirst("article.fck_detail > .description, .article__sapo, .detail-sapo, #articleContent > h2");
        if (lead != null && !lead.text().isBlank()) {
            blocks.add(new Block("lead", lead.text(), null, null));
            lead.remove();
        }
        if ("nhandan.vn".equals(host)) {
            var avatar = doc.selectFirst("figure.article__avatar");
            if (avatar != null) body.prependChild(avatar);
            var media = doc.selectFirst("video.cms-video source[src]");
            if (media != null) {
                var uri = RssReader.webUrl(media.attr("src"));
                if (uri != null && "https".equals(uri.getScheme()) && "cdn.nhandan.vn".equals(uri.getHost())
                        && uri.getPort() == -1 && uri.getPath().endsWith(".m3u8")) {
                    blocks.add(new Block("hls", "Video của Báo Nhân Dân", uri.toString(), null));
                }
            }
        }
        for (var node : body.select("p, h2, h3, h4, li, img, blockquote, tr")) {
            if (node.closest("figcaption, .PhotoCMS_Caption, .caption") != null) continue;
            if (node.tagName().equals("img")) {
                var src = imageUrl(node);
                var figure = node.closest("figure, .VCSortableInPreviewMode");
                var caption = figure == null ? null : figure.selectFirst("figcaption, .PhotoCMS_Caption, .caption");
                blocks.add(new Block("image", node.attr("alt"), src, caption == null ? "" : caption.text()));
                continue;
            }
            if (node.children().stream().anyMatch(child -> child.is("p, li")) || node.text().isBlank()) continue;
            blocks.add(node.tagName().startsWith("h") ? new Block("heading", node.text(), null, null)
                : Block.paragraph(node.text()));
        }
        return List.copyOf(blocks);
    }

    public List<Block> demo(String url) {
        var blocks = new ArrayList<Block>();
        for (var text : sample(url)) blocks.add(Block.paragraph(text));
        if (blocks.size() > 1) blocks.add(1, new Block("image", "Bàn làm việc", "/editorial-desk.webp", "Ảnh minh họa · Góc Tin"));
        return blocks;
    }

    private List<String> sample(String url) {
        return switch (URI.create(url).getPath()) {
            case "/java-rss" -> List.of("Trong buổi thực hành, mỗi nhóm viết một chương trình Java để đọc hai nguồn RSS. Cả hai nguồn cùng đăng một bài với đường dẫn hơi khác nhau.",
                "Nhóm bỏ tham số theo dõi khỏi đường dẫn trước khi so sánh. Kết quả là bản tin chỉ hiện bài một lần và vẫn ghi đủ hai nguồn.");
            case "/javascript" -> List.of("Nhóm dùng JavaScript để người đọc đổi cỡ chữ ngay trên trang. Trình duyệt lưu lựa chọn để lần mở tiếp theo vẫn giữ nguyên cách hiển thị.");
            case "/notice" -> List.of("Câu lạc bộ sinh hoạt lúc 9 giờ sáng thứ Bảy tại phòng máy. Mỗi nhóm chuẩn bị một nguồn RSS để cùng thực hành lọc tin.");
            case "/promo" -> List.of("Câu lạc bộ dành tặng sinh viên một buổi học thử Java. Người tham gia sẽ viết chương trình đầu tiên và chạy thử tại phòng máy.");
            default -> List.of();
        };
    }
}
