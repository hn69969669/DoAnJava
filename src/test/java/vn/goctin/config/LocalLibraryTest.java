package vn.goctin.config;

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
    @ValueSource(strings={"normal","demo"})
    void reusesPortableDatabaseWithoutMixingProfiles(String mode, @org.junit.jupiter.api.io.TempDir java.nio.file.Path root) {
        try (var context = new GenericApplicationContext()) {
            var env = context.getEnvironment();
            env.setActiveProfiles(mode);
            env.getPropertySources().addFirst(new SimpleCommandLinePropertySource(
                "--app.portable=true", "--LOCALAPPDATA=" + root, "--server.port=8181"));
            new LocalLibrary().initialize(context);
            var suffix = mode.equals("demo") ? "demo-8181/data/goc-tin-demo" : "normal/data/goc-tin";
            assertThat(env.getProperty("spring.datasource.url")).endsWith("/GocTin-Portable/" + suffix + ";WRITE_DELAY=0");
            assertThat(env.getProperty("app.portable-active")).isEqualTo("true");
        }
    }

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

    @Test void rejectsMixedModesBeforeCreatingAnyFiles() {
        try (var context = new GenericApplicationContext()) {
            context.getEnvironment().setActiveProfiles("personal", "demo");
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
