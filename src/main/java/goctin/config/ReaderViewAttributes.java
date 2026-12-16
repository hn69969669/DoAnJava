package goctin.config;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import goctin.source.CatalogService;

@ControllerAdvice
class ReaderViewAttributes {
    private static final DateTimeFormatter VI_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final CatalogService catalog;
    private final String library;

    ReaderViewAttributes(CatalogService catalog, @Value("${app.active-library:}") String library) {
        this.catalog = catalog;
        this.library = library;
    }

    @ModelAttribute("libraryName")
    String libraryName() {
        return library;
    }

    @ModelAttribute("libraryStorage")
    String libraryStorage() {
        return library.isEmpty() ? "goctin." : "goctin." + (demo() ? "demo." : "normal.") + library + ".";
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
