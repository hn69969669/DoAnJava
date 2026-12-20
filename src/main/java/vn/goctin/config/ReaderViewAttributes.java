package vn.goctin.config;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import vn.goctin.source.CatalogService;
import vn.goctin.reader.TopicSuggestions;

@ControllerAdvice
class ReaderViewAttributes {
    private static final DateTimeFormatter VI_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final CatalogService catalog;
    private final String library;
    private final String mode;
    private final boolean portable;
    @ModelAttribute("modeLabel")
    String modeLabel() {
        return demo() ? "Demo" : "personal".equals(mode) ? "Cá nhân" : "Thông thường";
    }

    ReaderViewAttributes(CatalogService catalog, @Value("${app.active-library:}") String library, @Value("${app.mode:normal}") String mode,
                         @Value("${app.portable-active:false}") boolean portable) {
        this.portable = portable;
        this.mode = mode;
        this.catalog = catalog;
        this.library = library;
    }

    @ModelAttribute("filterTopics")
    List<TopicSuggestions.Topic> filterTopics() {
        return TopicSuggestions.topics();
    }

    @ModelAttribute("libraryName")
    String libraryName() {
        return library;
    }

    @ModelAttribute("libraryStorage")
    String libraryStorage() {
        if (portable) return "goctin.";
        return "goctin.v2." + (demo() ? "demo" : mode) + "." + library + ".";
    }

    @ModelAttribute("demo")
    boolean demo() {
        return catalog.isDemo();
    }

    @ModelAttribute("dateFormat")
    DateTimeFormatter dateFormat() {
        return VI_TIME;
    }
}
