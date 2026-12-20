package vn.goctin.backup;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BackupArchiveTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void roundTripsUtf8AndNullWithoutDatabaseOrSpring() throws Exception {
        Map<String, List<List<String>>> data = Map.of("content_item", List.of(Arrays.asList("Tiếng Việt", null)));
        byte[] archive = BackupArchive.write(data, "demo");
        var entries = unzip(archive);
        assertThat(entries.keySet()).containsExactly("manifest.json", "data.json");
        var manifest = JSON.readTree(entries.get("manifest.json"));
        assertThat(manifest.get("formatVersion").asInt()).isEqualTo(2);
        assertThat(manifest.get("schemaVersion").asString()).isEqualTo("10");
        assertThat(BackupArchive.read(archive, "demo")).isEqualTo(data);
        assertThatThrownBy(() -> BackupArchive.read(archive, "normal"))
                .isInstanceOf(BackupFormatException.class).hasMessageContaining("chế độ");
    }

    @Test
    void rejectsWrongManifestCountBeforeDatabaseValidation() throws Exception {
        var entries = unzip(BackupArchive.write(Map.of("content_item", List.of(List.of("A"))), "demo"));
        var manifest = (ObjectNode) JSON.readTree(entries.get("manifest.json"));
        manifest.putObject("counts").put("content_item", 2);
        entries.put("manifest.json", JSON.writeValueAsBytes(manifest));
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            for (var entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        assertThatThrownBy(() -> BackupArchive.read(buffer.toByteArray(), "demo"))
                .isInstanceOf(BackupFormatException.class).hasMessageContaining("Số dòng");
    }

    private static Map<String, byte[]> unzip(byte[] archive) throws IOException {
        var entries = new LinkedHashMap<String, byte[]>();
        try (var unzip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entry; (entry = unzip.getNextEntry()) != null;) {
                entries.put(entry.getName(), unzip.readAllBytes());
            }
        }
        return entries;
    }
}
