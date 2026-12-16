package goctin.config;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.SimpleCommandLinePropertySource;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class LocalLibraryTest {
    @ParameterizedTest
    @ValueSource(strings={"", "../other", "a;b", "A", "two words", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void rejectsUnsafeLibraryNames(String value) {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                new SimpleCommandLinePropertySource("--app.library=" + value));
            assertThatThrownBy(() -> new LocalLibrary().initialize(context)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings={"spring.datasource.url", "spring.datasource.hikari.jdbc-url",
        "spring.datasource.jndi-name", "spring.flyway.url"})
    void rejectsAnExplicitDatabaseWhenSelectingALibrary(String property) {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                new SimpleCommandLinePropertySource("--app.library=abc", "--" + property + "=jdbc:h2:mem:unrelated"));
            assertThatThrownBy(() -> new LocalLibrary().initialize(context)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test void rejectsAnExplicitDatabaseFromApplicationJson() {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("spring.application.json",
                Map.of("app.library", "abc", "spring.datasource.url", "jdbc:h2:mem:unrelated")));
            assertThatThrownBy(() -> new LocalLibrary().initialize(context)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
