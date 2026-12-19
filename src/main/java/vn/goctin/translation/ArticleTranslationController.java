package vn.goctin.translation;

import vn.goctin.content.ContentRepository;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ArticleTranslationController {
    private final ContentRepository content;
    private final ArticleTranslations translations;

    ArticleTranslationController(ContentRepository content, ArticleTranslations translations) {
        this.content = content;
        this.translations = translations;
    }

    @PostMapping(path = "/api/articles/{id}/translation", produces = "application/json")
    ResponseEntity<?> translate(@PathVariable("id") long id) {
        var article = content.findByIdAndPlatformAndAvailableTrue(id, "NEWS")
            .filter(item -> "en".equals(item.getLanguage()));
        if (article.isEmpty()) return error(HttpStatus.NOT_FOUND, "Không tìm thấy bài RSS tiếng Anh.");
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(translations.translate(article.get()));
        } catch (ArticleTranslations.Unavailable ex) {
            HttpStatus status = switch (ex.problem) {
                case BUSY, LIMIT -> HttpStatus.TOO_MANY_REQUESTS;
                case DISABLED, PROVIDER -> HttpStatus.SERVICE_UNAVAILABLE;
            };
            return error(status, ex.problem.message);
        }
    }

    private static ResponseEntity<?> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(Map.of("message", message));
    }
}
