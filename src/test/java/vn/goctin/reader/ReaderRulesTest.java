package vn.goctin.reader;

import org.junit.jupiter.api.Test;
import vn.goctin.content.ContentItem;
import java.time.Instant;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class ReaderRulesTest {
    @Test void preservesVietnameseAccentsAndNormalizesDecomposedText() {
        var rule = new ReaderRules.Rule("INCLUDE","Việt",ReaderRules.boundary(ReaderRules.normal("Việt")));
        assertThat(ReaderRules.decide(article("Tiếng VIE\u0323\u0302T","tóm tắt"),List.of(rule)).show()).isTrue();
        assertThat(ReaderRules.decide(article("Tieng Viet","tóm tắt"),List.of(rule)).show()).isFalse();
    }

    @Test void doesNotMatchAcrossFieldsOrInsideWordsAndExclusionWins() {
        var include = new ReaderRules.Rule("INCLUDE","Java",ReaderRules.boundary("java"));
        var phrase = new ReaderRules.Rule("INCLUDE","mã nguồn",ReaderRules.boundary("mã nguồn"));
        var exclude = new ReaderRules.Rule("EXCLUDE","khuyến mãi",ReaderRules.boundary("khuyến mãi"));
        assertThat(ReaderRules.decide(article("JavaScript","mã nguồn"),List.of(include)).show()).isFalse();
        assertThat(ReaderRules.decide(article("mã","nguồn"),List.of(phrase)).show()).isFalse();
        assertThat(ReaderRules.decide(article("Java","Có khuyến mãi"),List.of(include,exclude)).reason())
             .contains("Trích đoạn", "loại trừ");
    }

    private ContentItem article(String title,String excerpt) {
        var now = Instant.now();
        var item = new ContentItem("id","fixture","https://example.org",now);
        item.enrich(title,excerpt,null,null,now);
        return item;
    }
}
