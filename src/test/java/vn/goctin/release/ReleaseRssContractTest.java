package vn.goctin.release;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReleaseRssContractTest {
    @Test void followsPaginationAndKeepsOriginalUrlToIdMapping() throws Exception {
        var stories = ReleaseRssTest.stories(page -> Jsoup.parse(switch (page) {
            case "/?source=5&page=0" -> card("31", "a", "/items/31/read?source=5") + "<nav class='pager'><a href='/page=1'>Sau →</a></nav>";
            case "/?source=5&page=1" -> card("32", "b", "/items/32/read").replace(">Story<", ">Sau →<");
            default -> throw new AssertionError("Unexpected page " + page);
        }), "5");
        assertThat(stories).containsEntry("https://example.invalid/a", "31")
            .containsEntry("https://example.invalid/b", "32").hasSize(2);
    }

    @Test void detectsRepeatedUrlOrIdentityAcrossPages() {
        for (var invalid : new String[]{card("32", "a", "/items/32/read"), card("31", "b", "/items/31/read")}) {
            assertThatThrownBy(() -> ReleaseRssTest.stories(page -> Jsoup.parse(page.endsWith("=0")
                ? card("31", "a", "/items/31/read") + "<nav class='pager'><a href='/page=1'>Sau →</a></nav>"
                : invalid), "5")).isInstanceOf(AssertionError.class).hasMessageContaining("Duplicate");
        }
    }

    @Test void checksThatReadingLinkPointsAtTheCardIdentity() {
        assertThatThrownBy(() -> ReleaseRssTest.stories(page -> Jsoup.parse(
            card("31", "a", "/items/32/read")), "5")).isInstanceOf(AssertionError.class)
            .hasMessageContaining("Incorrect reading URL");
    }

    private static String card(String id, String original, String reading) {
        return """
            <article data-item-id="%s"><a class="original" href="https://example.invalid/%s">Original</a>
            <a class="headline" href="%s">Story</a></article>
            """.formatted(id, original, reading);
    }
}
