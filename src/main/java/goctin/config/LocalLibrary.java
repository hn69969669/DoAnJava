package goctin.config;

import java.util.Map;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.Profiles;

/** Select one local database before Flyway or the connection pool starts. */
public final class LocalLibrary implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        var env = context.getEnvironment();
        String name = env.getProperty("app.library");
        if (name == null) return;
        if (!name.matches("[a-z0-9][a-z0-9_-]{0,31}")) {
            throw new IllegalArgumentException("Tên hồ sơ cần 1–32 chữ thường a-z, số, gạch ngang hoặc gạch dưới, bắt đầu bằng chữ hoặc số.");
        }
        if (env.acceptsProfiles(Profiles.of("test"))) {
            throw new IllegalArgumentException("Không dùng hồ sơ cá nhân trong kiểm thử.");
        }
        var cli = env.getPropertySources().get("commandLineArgs");
        var json = env.getPropertySources().get("spring.application.json");
        if ((cli != null && cli.containsProperty("spring.datasource.url"))
                || (json != null && json.containsProperty("spring.datasource.url"))
                || env.getSystemEnvironment().containsKey("SPRING_DATASOURCE_URL")
                || env.getSystemProperties().containsKey("spring.datasource.url")
                || env.containsProperty("spring.flyway.url")
                || env.containsProperty("spring.datasource.hikari.jdbc-url")
                || env.containsProperty("spring.datasource.jndi-name")) {
            throw new IllegalArgumentException("Chọn hồ sơ hoặc đường dẫn DB riêng trong mỗi lần chạy.");
        }
        String mode = env.acceptsProfiles(Profiles.of("demo")) ? "demo" : "normal";
        String folder = "./data/libraries/library-" + name + "/";
        env.getPropertySources().addFirst(new MapPropertySource("localLibrary", Map.of(
            "spring.datasource.url", "jdbc:h2:file:" + folder + mode + ";WRITE_DELAY=0",
            "app.backup.preview-directory", folder + "restore-previews",
            "server.servlet.session.cookie.name", "GOCTIN-" + mode + "-" + name,
            "app.active-library", name
        )));
    }
}
