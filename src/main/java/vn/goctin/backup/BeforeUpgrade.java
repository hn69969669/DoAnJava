package vn.goctin.backup;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.zip.ZipInputStream;
import org.flywaydb.core.Flyway;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.stereotype.Component;

/** An H2 recovery copy stays beside its source. It is never part of the portable export. */
@Component
public class BeforeUpgrade implements FlywayMigrationStrategy {
    @Override
    public void migrate(Flyway flyway) {
        var info = flyway.info();
        var current = info.current();
        if (current != null && info.pending().length != 0) {
            try (var connection = flyway.getConfiguration().getDataSource().getConnection();
                 var sql = connection.createStatement()) {
                try (var row = sql.executeQuery("select database_path()")) {
                    row.next();
                    String file = row.getString(1);
                    if (file != null) {
                        var copy = Files.createTempFile(Path.of(file).getParent(),
                            "before-v" + current.getVersion() + "-", ".zip");
                        try (var backup = connection.createStatement()) {
                            backup.execute("BACKUP TO '" + copy.toString().replace("'", "''") + "'");
                        }
                        verify(copy);
                    }
                }
            } catch (IOException | SQLException e) {
                throw new IllegalStateException("Chưa kiểm chứng được bản sao H2. Đã dừng nâng cấp.", e);
            }
        }
        flyway.migrate();
    }

    static void verify(Path copy) throws IOException {
        boolean database = false;
        try (var zip = new ZipInputStream(Files.newInputStream(copy))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                long bytes = zip.transferTo(OutputStream.nullOutputStream()); // reads through the CRC check
                if (entry.getName().endsWith(".mv.db") && bytes > 0) database = true;
            }
        }
        if (!database) throw new IOException("Bản sao thiếu tệp H2.");
    }
}
