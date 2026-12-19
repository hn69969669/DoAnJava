package vn.goctin.config;

import java.util.Map;
import java.util.List;
import java.nio.file.*;
import java.io.IOException;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;


/** Select one local database before Flyway or the connection pool starts. */
public final class LocalLibrary implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        var env = context.getEnvironment();
        String name = env.getProperty("app.library");
        var profiles = env.getActiveProfiles();
        if (profiles.length == 0) profiles = env.getDefaultProfiles();
        if (profiles.length != 1 || !List.of("default","normal","personal","demo","test").contains(profiles[0])) {
            throw new IllegalArgumentException("Chỉ chọn một chế độ demo, normal hoặc personal.");
        }
        String mode = profiles[0].equals("default") ? "normal" : profiles[0];
        if (!"127.0.0.1".equals(env.getProperty("server.address","127.0.0.1"))) {
            throw new IllegalArgumentException("Góc Tin chỉ chạy tại 127.0.0.1.");
        }
        if (mode.equals("test") && name == null) {
            if (!env.getProperty("spring.datasource.url", "").startsWith("jdbc:h2:mem:")) {
                throw new IllegalArgumentException("Chế độ kiểm thử cần H2 trong bộ nhớ.");
            }
            return;
        }
        boolean named = name != null;
        if (!named) name = "mac-dinh";
        if (!name.matches("[a-z0-9][a-z0-9_-]{0,31}")) {
            throw new IllegalArgumentException("Tên hồ sơ cần 1–32 chữ thường a-z, số, gạch ngang hoặc gạch dưới, bắt đầu bằng chữ hoặc số.");
        }
        if (mode.equals("test")) {
            throw new IllegalArgumentException("Không dùng hồ sơ cá nhân trong kiểm thử.");
        }
        var cli = env.getPropertySources().get("commandLineArgs");
        var json = env.getPropertySources().get("spring.application.json");
        boolean custom = (cli != null && cli.containsProperty("spring.datasource.url"))
                || (json != null && json.containsProperty("spring.datasource.url"))
                || env.getSystemEnvironment().containsKey("SPRING_DATASOURCE_URL")
                || env.getSystemProperties().containsKey("spring.datasource.url");
        if ((named && custom) || env.containsProperty("spring.flyway.url")
                || env.containsProperty("spring.datasource.hikari.jdbc-url")
                || env.containsProperty("spring.datasource.jndi-name")) {
            throw new IllegalArgumentException("Chọn hồ sơ hoặc đường dẫn DB riêng trong mỗi lần chạy.");
        }
        String home = env.getProperty("app.data-root", Path.of(System.getProperty("user.home"), "GocTin", "v2").toString());
        var folder = Path.of(home).toAbsolutePath().normalize().resolve(mode).resolve("library-" + name);
        boolean portable = env.getProperty("app.portable", Boolean.class, false);
        String filename = "goctin";
        if (portable) {
            if (custom || named || !List.of("normal", "demo").contains(mode)) {
                throw new IllegalArgumentException("Bộ chạy cũ dùng thư viện riêng cho tin thật và mẫu.");
            }
            int port = env.getProperty("server.port", Integer.class, 8080);
            String local = env.getRequiredProperty("LOCALAPPDATA");
            if (!Path.of(local).isAbsolute() || local.contains(";") || port < 1 || port > 65535) {
                throw new IllegalArgumentException("Thư mục hoặc cổng của bộ chạy không hợp lệ.");
            }
            boolean demo = "demo".equals(mode);
            folder = Path.of(local, "GocTin-Portable", demo ? "demo-" + port : "normal", "data").normalize();
            filename = demo ? "goc-tin-demo" : "goc-tin";
            name = "portable";
        } else if (custom) {
            // Explicit H2 fixtures and restore rehearsals never share browser state with a named library.
            var url = env.getProperty("spring.datasource.url", "");
            if (!url.startsWith("jdbc:h2:")) throw new IllegalArgumentException("Cần cơ sở dữ liệu H2.");
            name = "thu-" + java.util.UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            folder = Path.of("data", "checks", name).toAbsolutePath();
        } else {
            if (folder.toString().contains(";")) throw new IllegalArgumentException("Đường dẫn hồ sơ không hợp lệ.");
            try {
                Files.createDirectories(folder.getParent());
                var marker = folder.resolve("library-v2");
                String identity = mode + "/" + name;
                if (Files.notExists(folder)) {
                    Files.createDirectory(folder);
                    Files.writeString(marker, identity, StandardOpenOption.CREATE_NEW);
                } else if (!Files.isRegularFile(marker) || !Files.readString(marker).equals(identity)) {
                    throw new IllegalArgumentException("Thư mục đã tồn tại và chưa xác định được hồ sơ. Hãy chọn tên khác.");
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Không thể mở thư mục hồ sơ.", ex);
            }
        }
        String url = custom ? env.getRequiredProperty("spring.datasource.url")
            : "jdbc:h2:file:" + folder.resolve(filename).toString().replace('\\','/') + ";WRITE_DELAY=0";
        env.getPropertySources().addFirst(new MapPropertySource("localLibrary", Map.of(
            "server.address", "127.0.0.1",
            "spring.datasource.url", url,
            "app.backup.preview-directory", folder.resolve("restore-previews").toString(),
            "server.servlet.session.cookie.name", "GOCTIN2-" + mode + "-" + name,
            "app.portable-active", portable,
            "app.library-directory", folder.toString(),
            "app.mode", mode, "app.active-library", name
        )));
    }
}
