package vn.goctin.backup;

import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Owns the portable ZIP/JSON format; never opens a database. */
final class BackupArchive {
    static final String SCHEMA_VERSION = "10";
    private static final int FORMAT_VERSION = 2;
    private static final int MANIFEST_LIMIT = 64 * 1024;
    private static final int PAYLOAD_LIMIT = 16 * 1024 * 1024;
    private static final String PAYLOAD = "data.json";
    private static final String MANIFEST = "manifest.json";
    private static final Set<String> LEGACY_SCHEMAS = Set.of("5", "6", "7");
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private static final TypeReference<Map<String, List<List<String>>>> DATA_TYPE = new TypeReference<>() {};

    private record Manifest(int formatVersion, String applicationVersion, String schemaVersion, String profile,
                            Instant createdAt, String sha256, Map<String, Integer> counts) {}

    private BackupArchive() {}

    static byte[] write(Map<String, List<List<String>>> data, String profile) throws IOException {
        var payload = JSON.writeValueAsBytes(data);
        if (payload.length > PAYLOAD_LIMIT) {
            throw new BackupFormatException("Dữ liệu vượt giới hạn bản sao 16 MiB.");
        }
        var version = BackupArchive.class.getPackage().getImplementationVersion();
        var manifest = new Manifest(FORMAT_VERSION, version == null ? "0.1.0-SNAPSHOT" : version, SCHEMA_VERSION,
                profile, Instant.now(), digest(payload), counts(data));
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer)) {
            writeEntry(zip, MANIFEST, JSON.writeValueAsBytes(manifest));
            writeEntry(zip, PAYLOAD, payload);
        }
        return buffer.toByteArray();
    }

    static Map<String, List<List<String>>> read(byte[] archive, String expectedProfile) throws IOException {
        if (archive.length == 0 || archive.length > PAYLOAD_LIMIT + MANIFEST_LIMIT) {
            throw new BackupFormatException("Kích thước tệp sao lưu không hợp lệ.");
        }
        var input = Files.createTempFile("goctin-backup-", ".zip");
        try {
            Files.write(input, archive);
            try (var zip = new ZipFile(input.toFile())) {
                return decode(zip, expectedProfile);
            }
        } finally {
            Files.deleteIfExists(input);
        }
    }

    private static Map<String, List<List<String>>> decode(ZipFile zip, String expectedProfile) throws IOException {
        if (zip.size() != 2) throw new BackupFormatException("Gói phải có manifest.json và data.json.");
        var manifest = JSON.readValue(readEntry(zip, MANIFEST, MANIFEST_LIMIT), Manifest.class);
        if (manifest == null || !supported(manifest) || !expectedProfile.equals(manifest.profile())
                || manifest.createdAt() == null || manifest.applicationVersion() == null) {
            throw new BackupFormatException("Phiên bản hoặc chế độ của bản sao không phù hợp.");
        }
        var payload = readEntry(zip, PAYLOAD, PAYLOAD_LIMIT);
        if (!digest(payload).equals(manifest.sha256())) {
            throw new BackupFormatException("Checksum dữ liệu không khớp.");
        }
        var data = JSON.readValue(payload, DATA_TYPE);
        if (data == null) throw new BackupFormatException("Bản sao thiếu dữ liệu.");
        if (manifest.formatVersion() == 1) upgradeLegacyArticles(data);
        if (!counts(data).equals(manifest.counts())) {
            throw new BackupFormatException("Số dòng không khớp manifest.");
        }
        if (Set.of("5", "6", "7", "8").contains(manifest.schemaVersion())) {
            addDefaultArticleLanguage(data);
        }
        if (LEGACY_SCHEMAS.contains(manifest.schemaVersion())) {
            if (data.containsKey("reader_filter_scope")) {
                throw new BackupFormatException("Bản sao cũ không hỗ trợ phạm vi bộ lọc.");
            }
            data.put("reader_filter_scope", List.of()); // Older backups always applied to RSS only.
        }
        return data;
    }

    private static boolean supported(Manifest manifest) {
        return manifest.schemaVersion() != null && switch (manifest.formatVersion()) {
            case 1 -> LEGACY_SCHEMAS.contains(manifest.schemaVersion());
            case FORMAT_VERSION -> Set.of("6", "7", "8", "9", SCHEMA_VERSION).contains(manifest.schemaVersion());
            default -> false;
        };
    }

    private static void upgradeLegacyArticles(Map<String, List<List<String>>> data) {
        var articles = data.get("content_item");
        if (articles == null || articles.stream().anyMatch(row -> row == null || row.size() != 15)) {
            throw new BackupFormatException("Cấu trúc dòng không hợp lệ trong content_item.");
        }
        // Format 1 predates cover_url. Appending null preserves the original columns and row count.
        data.put("content_item", articles.stream().<List<String>>map(row -> {
            var upgraded = new ArrayList<>(row);
            upgraded.add(null);
            return upgraded;
        }).toList());
    }

    private static void addDefaultArticleLanguage(Map<String, List<List<String>>> data) {
        var articles = data.get("content_item");
        if (articles == null || articles.stream().anyMatch(row -> row == null || row.size() != 16)) {
            throw new BackupFormatException("Cấu trúc dòng không hợp lệ trong content_item.");
        }
        data.put("content_item", articles.stream().<List<String>>map(row -> {
            var upgraded = new ArrayList<>(row);
            upgraded.add("vi");
            return upgraded;
        }).toList());
    }

    private static Map<String, Integer> counts(Map<String, List<List<String>>> data) {
        Map<String, Integer> result = new TreeMap<>();
        data.forEach((table, rows) -> {
            if (rows == null) throw new BackupFormatException("Cấu trúc dòng không hợp lệ trong " + table + ".");
            result.put(table, rows.size());
        });
        return result;
    }

    private static byte[] readEntry(ZipFile zip, String name, int limit) throws IOException {
        var entry = zip.getEntry(name);
        if (entry == null || entry.isDirectory()) throw new BackupFormatException("Thiếu " + name + ".");
        try (var stream = zip.getInputStream(entry)) {
            byte[] bytes = stream.readNBytes(limit + 1);
            if (bytes.length > limit) throw new BackupFormatException("Nội dung bản sao vượt giới hạn.");
            return bytes;
        }
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    private static String digest(byte[] payload) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
