package vn.goctin.source;

import java.net.URI;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ArticlePageTest {
    @Test
    void onlyDirectPublisherUrls() {
        assertThat(ArticlePage.allowed(URI.create("https://thanhnien.vn/tin.htm"))).isTrue();
        for (String url : new String[]{"https://vnexpress.net.invalid/a.html", "http://vnexpress.net/a.html",
                "https://localhost/a.htm", "https://other@vnexpress.net/a.html", "https://vnexpress.net:81/a.html"}) {
            assertThat(ArticlePage.allowed(URI.create(url))).isFalse();
        }
    }

    @Test
    void keepsPhotoOrderAndCaptionWithoutReplayingMarkup() {
        var doc = Jsoup.parse("""
            <div class="article__body"><p>Trước</p><figure>
            <img src="data:image/gif;base64,AA" data-src="https://cdn.nhandan.vn/a.jpg" onerror="evil()">
            <figcaption><p>Chú thích</p></figcaption></figure><h2>Sau</h2>
            <img src="https://cdn.nhandan.vn.bad.test/b.jpg"></div>
            """);
        var blocks = ArticlePage.extract(doc, "nhandan.vn");
        assertThat(blocks).extracting(ArticlePage.Block::kind).containsExactly("p","image","heading","image");
        assertThat(blocks.get(1).src()).isEqualTo("https://cdn.nhandan.vn/a.jpg");
        assertThat(blocks.get(1).caption()).isEqualTo("Chú thích");
        assertThat(blocks.get(3).src()).isNull();
    }

    @Test
    void includesPublisherLeadAndHeroButSkipsRelatedStories() {
        var doc = Jsoup.parse("""
            <div class="article__sapo">Mở đầu</div>
            <figure class="article__avatar"><img src="https://cdn.nhandan.vn/hero.jpg"><figcaption>Ảnh đầu</figcaption></figure>
            <div class="article__body"><p>Thân bài</p><div class="article-relate"><p>Khác</p></div></div>
            """);
        var blocks = ArticlePage.extract(doc, "nhandan.vn");
        assertThat(blocks).extracting(ArticlePage.Block::kind).containsExactly("lead","image","p");
        assertThat(blocks.get(1).caption()).isEqualTo("Ảnh đầu");
    }

    @Test
    void textOnlyInsideStory() {
        var doc = Jsoup.parse("""
            <p>Menu</p><article class="fck_detail"><p>Góc <b>Tin</b></p>
            <aside><p>Đề xuất</p></aside><script>alert(1)</script><p>Đoạn hai</p></article>
            """);
        assertThat(ArticlePage.extract(doc, "vnexpress.net")).extracting(ArticlePage.Block::text).containsExactly("Góc Tin", "Đoạn hai");
        assertThat(ArticlePage.extract(doc, "dantri.com.vn")).isEmpty();
    }
}
