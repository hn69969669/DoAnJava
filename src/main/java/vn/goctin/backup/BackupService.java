package vn.goctin.backup;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.goctin.source.CatalogService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

@Service
class BackupService {
    private static final int MAX_LISTED_MISSING_SOURCES = 10;
    record RestorePreview(Path database, int articles, int missingSourceCount, List<String> listedMissingSourceKeys) {}

    private final BackupStore store;
    private final CatalogService catalog;
    private final Path previews;

    BackupService(BackupStore store, CatalogService catalog,
                  @Value("${app.backup.preview-directory:./data/restore-previews}") Path previews) {
        this.store = store;
        this.catalog = catalog;
        this.previews = previews.toAbsolutePath().normalize();
    }

    byte[] exportArchive() throws IOException {
        var data = store.snapshot();
        BackupStore.validate(data, catalog.isDemo());
        return BackupArchive.write(data, profile());
    }

    RestorePreview restore(byte[] archive) throws IOException {
        var data = BackupArchive.read(archive, profile());
        BackupStore.validate(data, catalog.isDemo());
        // Historical sources stay in the restored DB, but only installed keys can participate in the feed.
        var installedKeys = catalog.rssKeys();
        var missing = data.get("source_target").stream().map(source -> source.get(1))
                .filter(key -> key != null && !installedKeys.contains(key)).sorted().toList();
        return new RestorePreview(createPreview(data), data.get("content_item").size(), missing.size(),
                List.copyOf(missing.subList(0, Math.min(missing.size(), MAX_LISTED_MISSING_SOURCES))));
    }

    private Path createPreview(Map<String, List<List<String>>> data) throws IOException {
        Files.createDirectories(previews);
        if (previews.toString().contains(";")) throw new IOException("Đường dẫn DB thử không hợp lệ.");
        var folder = Files.createTempDirectory(previews, profile() + "-");
        var database = folder.resolve("goctin");
        var url = "jdbc:h2:file:" + database.toString().replace('\\', '/') + ";WRITE_DELAY=0";
        try {
            var flyway = Flyway.configure().dataSource(url, "sa", "").load();
            flyway.migrate();
            if (!BackupArchive.SCHEMA_VERSION.equals(flyway.info().current().getVersion().getVersion())) {
                throw new IllegalStateException("Phiên bản lược đồ đích không được hỗ trợ.");
            }
            try (var connection = DriverManager.getConnection(url, "sa", "")) {
                BackupStore.importInto(connection, data);
            }
            Files.createFile(folder.resolve("READY"));
            return database;
        } catch (SQLException ex) {
            var issue = new BackupFormatException("Dữ liệu vi phạm ràng buộc hoặc tham chiếu của Góc Tin.", ex);
            discard(folder, issue);
            throw issue;
        } catch (IOException | RuntimeException ex) {
            discard(folder, ex);
            throw ex;
        }
    }

    private static void discard(Path folder, Exception error) {
        try {
            for (String name : List.of("goctin.mv.db", "goctin.trace.db", "goctin.lock.db")) {
                Files.deleteIfExists(folder.resolve(name));
            }
            Files.deleteIfExists(folder);
        } catch (IOException cleanup) {
            error.addSuppressed(cleanup);
        }
    }

    String profile() { return catalog.isDemo() ? "demo" : "normal"; }
}
