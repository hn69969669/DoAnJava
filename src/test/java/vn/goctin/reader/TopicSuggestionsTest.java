package vn.goctin.reader;

import org.junit.jupiter.api.Test;

import java.text.Normalizer;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class TopicSuggestionsTest {

    @Test void usesStableIdsAndDoesNotDuplicateEitherRuleGroup() {
        var draft = TopicSuggestions.apply("JAVA", "pubg", new String[]{"gaming", "programming", "gaming"}, "include");
        assertThat(draft.include().lines().toList()).containsExactly("JAVA", "JavaScript", "Python", "RSS",
            "mã nguồn mở", "game", "Liên Quân", "eSports");
        assertThat(draft.exclude()).isEqualTo("pubg");
        assertThat(draft.topic()).isEqualTo("programming");
        assertThat(draft.added()).isEqualTo(7);
    }

    @Test void handlesUnicodeAndUsingExclusionsAsDestination() {
        String decomposed = Normalizer.normalize("bóng đá", Normalizer.Form.NFD);
        var draft = TopicSuggestions.apply(decomposed, "Thể thao", new String[]{"sports"}, "exclude");
        assertThat(draft.exclude().lines().toList()).containsExactly("Thể thao", "bóng chuyền", "cầu lông");
        assertThat(draft.include()).isEqualTo(decomposed);
    }

    @Test void boundsDraftAndOnlyAcceptsCatalogueIds() {
        var existing = IntStream.range(0, 49).mapToObj(i -> "topic-" + i)
            .collect(java.util.stream.Collectors.joining("\n"));
        var draft = TopicSuggestions.apply(existing, "", new String[]{"programming"}, "include");
        assertThat(draft.include().lines().count()).isEqualTo(50);
        assertThat(draft.added()).isEqualTo(1);
        assertThat(TopicSuggestions.apply("keep", "hold", new String[]{"<script>"}, "include").topic()).isNull();
        assertThat(TopicSuggestions.apply("keep", "hold", new String[]{"programming"}, "other").include())
            .isEqualTo("keep");
        String longLine = "x".repeat(8_000);
        assertThat(TopicSuggestions.apply(longLine, "", new String[]{"programming"}, "include").include())
            .isEqualTo(longLine);
    }
}
