package vn.goctin.tooling;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.*;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.*;

/**
 * Standalone Java 21 packaging tool. Run with: java src/test/java/vn/goctin/tooling/DongGoiNhom.java --help.
 * Does not extract input archives, run the JAR, or consult local account data.
 */
public class DongGoiNhom {
    static final String JAR = "goc-tin-0.1.0-SNAPSHOT.jar";
    static final String MANIFEST = "CHECKSUMS_SHA256.txt";
    static final String HELPER = "src/test/java/vn/goctin/tooling/DongGoiNhom.java";
    static final String VERIFY_TOOL = "tools/DongGoiNhom.java";
    static final String GUIDE = "docs/ban-giao/HUONG_DAN_HOP_NHAT.md";
    static final String GETTING_STARTED = "BAT_DAU.md";
    static final String DEMO = "CHAY_DEMO_DOC_LAP.cmd";
    static final String DEMO_SOURCE = "docs/ban-giao/" + DEMO;
    static final String CLASSES = "BOOT-INF/classes/";
    private static final String CHANGE_TEMPLATE = ".github/ISSUE_TEMPLATE/change.md";
    static final int MAX_FILE = 128 * 1024 * 1024;
    static final long MAX_TOTAL = 2L * MAX_FILE;
    static final int MAX_ENTRIES = 4096;
    static final Charset UTF8 = StandardCharsets.UTF_8;
    static final Set<String> BUILD_ROOT = Set.of("pom.xml", "mvnw", "mvnw.cmd");
    static final Map<String, Set<String>> TREES = Map.of(
            "src/main", Set.of(".css", ".html", ".java", ".js", ".sql", ".tsv", ".webp", ".xml", ".yml"),
            "src/test", Set.of(".java", ".MockMaker", ".yml", ".js", ".mjs", ".cjs", ".json", ".xml", ".txt"),
            ".mvn", Set.of(".properties"),
            ".github", Set.of(".yml", ".yaml"),
            "tools/browser-checks", Set.of(".md", ".py"),
            "tools/bench", Set.of(".java", ".md"),
            "tools/browser-qa/src/test", Set.of(".java", ".sql"));
    // CI metadata and independent tool modules are not inputs required to build the application.
    // If present, tool files still participate in the source/stage equality check.
    private static final Set<String> OPTIONAL_BUILD_TREES = Set.of(".github", "tools/browser-checks",
            "tools/bench", "tools/browser-qa/src/test");
    static final Set<String> REQUIRED = Set.of("pom.xml", "mvnw", "mvnw.cmd", ".mvn/wrapper/maven-wrapper.properties",
            "src/main/java/vn/goctin/GocTinApplication.java", "src/test/resources/application-test.yml",
            "README.md", "CHAY_HO_SO.cmd", DEMO_SOURCE, GUIDE, HELPER);
    static final Set<String> SUPPORT = Set.of(
            ".env.example", ".gitignore", ".gitattributes", "AGENTS.md", "README.md", "CONTRIBUTING.md", "TIEN_DO.md",
            "CHAY_DEMO.cmd", "CHAY_THUONG.cmd", "CHAY_HO_SO.cmd",
            "docs/BAN_GIAO_2026-12-17.md", "docs/HUONG_DAN_HOC.md", "docs/KE_HOACH.md", "docs/duy-tri-du-an.md",
            "Others/README.md",
            "docs/NGUON_DU_LIEU.md", "docs/SAN_PHAM.md", "docs/THIET_KE_KY_THUAT.md",
            "docs/THIET_KE_SAO_LUU_KHOI_PHUC.md", "docs/chay-goc-tin.md", "docs/doc-ma-nguon.md",
            "Others/tai-lieu/CHAY_CLOUD.md", "Others/tai-lieu/MA_TRAN_KIEM_THU.md", "Others/tai-lieu/NGHIEM_THU_M5.md",
            "Others/tai-lieu/QUY_TRINH_AI.md", "Others/tai-lieu/THU_NGHIEM_TOAN_VAN_NHAN_DAN.md",
            "Others/kiem-thu/evidence/QA-02.md", "Others/kiem-thu/evidence/QA-03.md",
            "docs/hoc-tap/Huong-dan-hoc-Java-qua-Goc-Tin.pdf", HELPER, GUIDE, DEMO_SOURCE,
            "docs/ban-giao/HUONG_DAN_DEMO.md", "docs/ban-giao/KICH_BAN_BAO_VE.md", "docs/ban-giao/PHIEU_DIEN_TAP.md",
            "tools/release/README.md", "tools/README.md", "tools/browser-qa/pom.xml", "tools/browser-qa/README.md", "docs/README.md", "docs/maintenance/CHECKLIST.md",
            "docs/lich-su/nhat-ky-2026-12.md",
            "Others/ban-giao-huong-dan/PHIEU_NGHIEM_THU_YOUTUBE.md");
    static final Map<String, String> ALIASES = Map.of(GUIDE, GETTING_STARTED, HELPER, VERIFY_TOOL,
            "CHAY_HO_SO.cmd", "CHAY_HO_SO.cmd", DEMO_SOURCE, DEMO);
    static final Set<String> PRIVATE_DIRS = Set.of(".git", ".ssh", ".aws", ".codex", ".idea", ".vscode", "node_modules");
    static final Pattern WINDOWS_INVALID = Pattern.compile("[:<>|\"?*\\\\\\p{Cntrl}]|^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\.|$)",
            Pattern.CASE_INSENSITIVE);
    static final Pattern PRIVATE_NAME = Pattern.compile("^\\.env(?:\\..*)?$"
            + "|^(?:id_rsa|id_ed25519|credentials?|oauth_tokens?|tokens?)(?:\\.|$)"
            + "|^client[_-]secrets?(?:[_.-]|$)|\\.(?:mv\\.db|trace\\.db|db|sqlite(?:3)?(?:-wal|-shm)?"
            + "|pem|key|pfx|p12|jks|keystore|kdbx)(?:$|\\.)", Pattern.CASE_INSENSITIVE);
    static final Pattern PRIVATE_DATA = Pattern.compile("-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----"
            + "|GOCSPX-[A-Za-z0-9_-]{16,}|AIza[0-9A-Za-z_-]{35}|ya29\\.[A-Za-z0-9_.-]{20,}"
            + "|1//[A-Za-z0-9_-]{30,}|gh[opsu]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{24,}");
    static final Pattern HEX = Pattern.compile("[a-f0-9]{64}");

    record Report(String jarSha, int files) {}

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    static String hash(byte[] bytes) {
        return HexFormat.of().formatHex(digest().digest(bytes));
    }

    static String hash(Path file) throws IOException {
        MessageDigest digest = digest();
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) >= 0;) digest.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    static String utf8(byte[] data) throws CharacterCodingException {
        return UTF8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
    }

    static String pathKey(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFC).toUpperCase(Locale.ROOT)
                .toLowerCase(Locale.ROOT);
    }

    static String safeName(String name) {
        for (String part : name.split("/", -1)) {
            require(!part.isEmpty() && !part.equals(".") && !part.equals("..")
                            && !part.endsWith(" ") && !part.endsWith(".") && !WINDOWS_INVALID.matcher(part).find(),
                    "Đường dẫn không an toàn hoặc không dùng được trên Windows.");
            require(part.equals(".env.example") || !PRIVATE_NAME.matcher(part).find(),
                    "Từ chối tên tệp bí mật, khóa hoặc cơ sở dữ liệu.");
            require(!PRIVATE_DIRS.contains(pathKey(part)), "Từ chối thư mục riêng tư hoặc bộ nhớ đệm.");
        }
        return name;
    }

    private static Path absolute(Path path) { return path.toAbsolutePath().normalize(); }

    static BasicFileAttributes normal(Path path) throws IOException {
        var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        // A lexical path can contain a legitimate DOS 8.3 alias (e.g. the CI user's Temp
        // directory). Compare two canonical paths to isolate traversal through a link or junction
        // from ordinary name normalization. NOFOLLOW also covers links in parent components.
        if (attributes.isSymbolicLink() || attributes.isOther()
                || !path.toRealPath(LinkOption.NOFOLLOW_LINKS).equals(path.toRealPath()))
            throw new IOException("Từ chối liên kết hoặc junction trong đầu vào.");
        return attributes;
    }

    static byte[] disk(Path base, String name) throws IOException {
        safeName(name);
        Path current = base;
        normal(base);
        for (String part : name.split("/")) {
            current = current.resolve(part);
            normal(current);
        }
        var attrs = normal(current);
        require(attrs.isRegularFile() && attrs.size() <= MAX_FILE, "Tệp không thường hoặc quá lớn: " + name);
        byte[] bytes;
        try (InputStream input = Files.newInputStream(current, LinkOption.NOFOLLOW_LINKS)) {
            bytes = input.readNBytes((int) attrs.size() + 1);
        }
        require(bytes.length == attrs.size(), "Tệp đổi kích thước khi đọc: " + name);
        return bytes;
    }

    static void checkContent(String name, byte[] data) throws IOException {
        if (!name.endsWith(".webp") && !name.endsWith(".pdf") && !name.endsWith(".class"))
            require(!PRIVATE_DATA.matcher(new String(data, StandardCharsets.ISO_8859_1)).find(),
                    "Nội dung có mẫu khóa hoặc token thật; dừng tạo bản chia sẻ: " + name);
        if (name.endsWith(".env.example")) {
            for (String line : utf8(data).lines().map(String::strip).toList()) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                int equal = line.indexOf('=');
                require(equal > 0 && (line.substring(equal + 1).isBlank()
                                || Set.of("SERVER_PORT", "APP_SYNC_SCHEDULED_ENABLED").contains(line.substring(0, equal).strip())),
                        "Không đóng gói giá trị cá nhân trong .env.example.");
            }
        }
    }

    static boolean buildAllowed(String name) {
        if (BUILD_ROOT.contains(name) || name.equals(CHANGE_TEMPLATE)) return true;
        int last = name.lastIndexOf('.');
        return last >= 0 && TREES.entrySet().stream()
                .anyMatch(tree -> name.startsWith(tree.getKey() + "/") && tree.getValue().contains(name.substring(last)));
    }

    static Set<String> buildMembers(Path root, boolean ci) throws IOException {
        TreeSet<String> names = new TreeSet<>(BUILD_ROOT);
        for (String folder : TREES.keySet()) {
            if (!ci && folder.equals(".github")) continue;
            Path directory = root.resolve(folder);
            try {
                require(normal(directory).isDirectory(), "Thiếu thư mục build: " + folder);
            } catch (NoSuchFileException missing) {
                if (OPTIONAL_BUILD_TREES.contains(folder)) continue;
                throw missing;
            }
            Files.walkFileTree(directory, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attrs) throws IOException {
                    normal(path);
                    return path.endsWith("__pycache__") ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) throws IOException {
                    String name = safeName(root.relativize(path).toString().replace(File.separatorChar, '/'));
                    require(buildAllowed(name), "Tệp ngoài danh mục trong thư mục build: " + name);
                    require(normal(path).isRegularFile(), "Tệp đầu vào không thường: " + name);
                    names.add(name);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return names;
    }

    /*
     * ZipFile exposes sizes and CRC but not Unix mode bits. Read the bounded central-directory mode
     * field, preserving type checks from the former packer without extracting file content.
     * ZIP64/split volumes are intentionally unsupported (this tool caps archives at 256 MiB).
     */
    static List<Long> centralRecords(RandomAccessFile zip) throws IOException {
        long size = zip.length();
        require(size <= MAX_TOTAL && size >= 22, "Kích thước ZIP không hợp lệ.");
        long end = size - 22;
        while (end >= Math.max(0, size - 65557)) {
            zip.seek(end);
            if (le32(zip) == 0x06054b50L) {
                zip.seek(end + 20);
                if (end + 22 + le16(zip) == size) break;
            }
            end--;
        }
        require(end >= Math.max(0, size - 65557), "ZIP thiếu mục kết thúc.");
        zip.seek(end + 4);
        require(le16(zip) == 0 && le16(zip) == 0, "Không hỗ trợ ZIP nhiều đĩa.");
        int here = le16(zip), count = le16(zip);
        long centralSize = le32(zip), centralOffset = le32(zip);
        require(here == count && count <= MAX_ENTRIES && centralOffset + centralSize == end,
                "Thư mục ZIP vượt giới hạn hoặc không hợp lệ.");
        var result = new ArrayList<Long>(count);
        long current = centralOffset;
        for (int i = 0; i < count; ++i) {
            require(current + 46 <= end, "Mục ZIP bị cắt.");
            zip.seek(current);
            require(le32(zip) == 0x02014b50L, "Mục ZIP sai định dạng.");
            zip.seek(current + 28);
            int file = le16(zip), extra = le16(zip), comment = le16(zip);
            require(le16(zip) == 0 && file > 0, "Mục ZIP không hợp lệ.");
            zip.seek(current + 38);
            require(((le32(zip) >>> 16) & 0170000) != 0120000, "ZIP không chấp nhận liên kết tượng trưng.");
            result.add(current);
            current += 46L + file + extra + comment;
        }
        require(current == end, "Dữ liệu thừa trong thư mục ZIP.");
        return result;
    }

    private static int le16(RandomAccessFile file) throws IOException {
        return Short.toUnsignedInt(Short.reverseBytes(file.readShort()));
    }

    private static long le32(RandomAccessFile file) throws IOException {
        return Integer.toUnsignedLong(Integer.reverseBytes(file.readInt()));
    }

    static Map<String, ZipEntry> checkedEntries(ZipFile zip, Path path, boolean directories) throws IOException {
        List<Long> records;
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
            records = centralRecords(file);
        }
        require(records.size() == zip.size(), "Số mục ZIP không khớp.");
        var index = new TreeMap<String, ZipEntry>();
        var seen = new HashSet<String>();
        long total = 0;
        for (ZipEntry entry : Collections.list(zip.entries())) {
            String id = entry.getName();
            String name = safeName(entry.isDirectory() ? id.substring(0, id.length() - 1) : id);
            long size = entry.getSize();
            require(seen.add(pathKey(name)) && (directories || !entry.isDirectory())
                            && size >= 0 && size <= MAX_FILE && (total += size) <= MAX_TOTAL,
                    "ZIP có tệp trùng tên, thư mục hoặc dung lượng ngoài giới hạn.");
            index.put(id, entry);
        }
        return index;
    }

    static byte[] archiveBytes(ZipFile zip, ZipEntry entry) throws IOException {
        require(entry != null, "ZIP thiếu tệp bắt buộc.");
        var crc = new CRC32();
        try (InputStream in = zip.getInputStream(entry)) {
            var bytes = in.readNBytes((int) entry.getSize() + 1);
            crc.update(bytes);
            require(bytes.length == entry.getSize() && crc.getValue() == entry.getCrc(), "ZIP lỗi kích thước hoặc CRC.");
            return bytes;
        }
    }

    static void checkJar(Path file, byte[] pom, Path built) throws IOException {
        try (var zip = new ZipFile(file.toFile(), UTF8)) {
            Map<String, ZipEntry> entries = checkedEntries(zip, file, true);
            String manifest = utf8(archiveBytes(zip, entries.get("META-INF/MANIFEST.MF")));
            require(manifest.lines().anyMatch("Start-Class: vn.goctin.GocTinApplication"::equals)
                            && manifest.lines().anyMatch("Build-Jdk-Spec: 21"::equals)
                            && entries.containsKey(CLASSES + "vn/goctin/GocTinApplication.class"),
                    "Không phải JAR Góc Tin build bằng JDK 21.");
            require(Arrays.equals(archiveBytes(zip, entries.get("META-INF/maven/vn.goctin/goc-tin/pom.xml")), pom),
                    "pom.xml trong JAR khác với nguồn bàn giao.");
            var packaged = new TreeSet<String>();
            for (var entry : entries.values()) {
                if (entry.isDirectory()) continue;
                var bytes = archiveBytes(zip, entry);
                String name = entry.getName();
                if (name.startsWith(CLASSES)) {
                    checkContent(name, bytes);
                    String resource = name.substring(CLASSES.length());
                    packaged.add(resource);
                    if (built != null)
                        require(Arrays.equals(bytes, disk(built, resource)),
                                "Nội dung JAR khác lớp/tài nguyên vừa build: " + resource);
                }
            }
            if (built != null) {
                var actual = new TreeSet<String>();
                Files.walkFileTree(built, new SimpleFileVisitor<>() {
                    @Override public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attrs) throws IOException {
                        normal(path);
                        return FileVisitResult.CONTINUE;
                    }
                    @Override public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) throws IOException {
                        require(normal(path).isRegularFile(), "Tệp build không thường.");
                        actual.add(built.relativize(path).toString().replace(File.separatorChar, '/'));
                        return FileVisitResult.CONTINUE;
                    }
                });
                require(actual.equals(packaged), "Danh sách lớp/tài nguyên trong JAR khác target/classes.");
            }
        }
    }

    private static final String OLD_TOOL = "Others/cong-cu/dong_goi_nhom.py";
    private static final String OLD_GUIDE = "Others/ban-giao-huong-dan/BAN_GIAO_NHOM_MAY_MOI.md";
    // Legacy archives are recognized by their former companion script in checkBundle;
    // none of these paths may enter a package produced with the current layout.
    private static final String OLD_AUTOMATION = "Others/automation/";
    private static final Set<String> OLD_SUPPORT = Set.of(OLD_TOOL, OLD_GUIDE, "PROMPT_TU_DONG.txt",
            "Others/tests/python/test_dong_goi_nhom.py", "Others/tests/python/test_youtube_oauth_local.py",
            "Others/cong-cu/doi_chieu_ung_vien.py",
            "Others/cong-cu/kiem_tra_youtube.py");
    private static final Map<String, String> LEGACY_PATHS = Map.ofEntries(
            Map.entry("docs/ban-giao/dong_goi_nhom.py", OLD_TOOL),
            Map.entry("docs/ban-giao/BAN_GIAO_NHOM_MAY_MOI.md", OLD_GUIDE),
            Map.entry("docs/ban-giao/doi_chieu_ung_vien.py", "Others/cong-cu/doi_chieu_ung_vien.py"),
            Map.entry("docs/ban-giao/kiem_tra_youtube.py", "Others/cong-cu/kiem_tra_youtube.py"),
            Map.entry("docs/ban-giao/PHIEU_NGHIEM_THU_YOUTUBE.md", "Others/ban-giao-huong-dan/PHIEU_NGHIEM_THU_YOUTUBE.md"),
            Map.entry("docs/ban-giao/test_dong_goi_nhom.py", "Others/tests/python/test_dong_goi_nhom.py"),
            Map.entry("automation/", OLD_AUTOMATION),
            Map.entry("docs/evidence/", "Others/kiem-thu/evidence/"),
            Map.entry("docs/MA_TRAN_KIEM_THU.md", "Others/tai-lieu/MA_TRAN_KIEM_THU.md"),
            Map.entry("docs/NGHIEM_THU_M5.md", "Others/tai-lieu/NGHIEM_THU_M5.md"),
            Map.entry("docs/QUY_TRINH_AI.md", "Others/tai-lieu/QUY_TRINH_AI.md"),
            Map.entry("docs/CHAY_CLOUD.md", "Others/tai-lieu/CHAY_CLOUD.md"),
            Map.entry("docs/THU_NGHIEM_TOAN_VAN_NHAN_DAN.md", "Others/tai-lieu/THU_NGHIEM_TOAN_VAN_NHAN_DAN.md"));

    static Map<String, String> aliases(boolean legacy, boolean oldest) {
        if (!legacy) return ALIASES;
        String guide = oldest ? "docs/ban-giao/BAN_GIAO_NHOM_MAY_MOI.md" : OLD_GUIDE;
        String tool = oldest ? "docs/ban-giao/dong_goi_nhom.py" : OLD_TOOL;
        return Map.of(guide, GETTING_STARTED, tool, "tools/dong_goi_nhom.py",
                "CHAY_HO_SO.cmd", "CHAY_HO_SO.cmd", DEMO_SOURCE, DEMO);
    }

    static boolean sourceAllowed(String name, boolean legacy, boolean oldest) {
        if (oldest) {
            for (var move : LEGACY_PATHS.entrySet()) {
                if (name.equals(move.getKey()) || move.getKey().endsWith("/") && name.startsWith(move.getKey())) {
                    name = move.getValue() + name.substring(move.getKey().length());
                    break;
                }
            }
        }
        return buildAllowed(name) || SUPPORT.contains(name) || legacy && (OLD_SUPPORT.contains(name)
                || name.startsWith(OLD_AUTOMATION) && (name.endsWith(".py") || name.endsWith(".json"))
                || name.startsWith("Others/tests/java/") && name.endsWith(".java")
                || name.startsWith("Others/tests/resources/") && (name.endsWith(".yml") || name.endsWith(".MockMaker")));
    }

    static Report checkBundle(Path archive, String expected) throws IOException {
        Path path = absolute(archive);
        var attrs = normal(path);
        require(attrs.isRegularFile() && attrs.size() <= MAX_TOTAL, "ZIP không phải tệp thường hoặc quá lớn.");
        if (expected != null) {
            require(HEX.matcher(expected).matches(), "SHA-256 phải có đúng 64 chữ số hex.");
            require(hash(path).equals(expected), "SHA-256 toàn bộ ZIP không khớp mã người gửi.");
        }
        try (var zip = new ZipFile(path.toFile(), UTF8)) {
            var entries = checkedEntries(zip, path, false);
            boolean legacy = !entries.containsKey(VERIFY_TOOL) && entries.containsKey("tools/dong_goi_nhom.py");
            boolean oldest = legacy && entries.containsKey("source/automation/verify.py")
                    && !entries.containsKey("source/Others/automation/verify.py");
            var aliases = aliases(legacy, oldest);
            var required = new HashSet<>(REQUIRED);
            if (legacy) {
                required.removeAll(Set.of(HELPER, GUIDE, "src/test/resources/application-test.yml"));
                required.add(oldest ? "automation/verify.py" : "Others/automation/verify.py");
                if (!oldest) {
                    String mavenProfile = "src/test/resources/application-test.yml";
                    String priorProfile = "Others/tests/resources/application-test.yml";
                    boolean mavenLayout = entries.containsKey("source/" + mavenProfile);
                    require(entries.keySet().stream().noneMatch(name -> mavenLayout
                                    ? name.startsWith("source/Others/tests/java/") || name.startsWith("source/Others/tests/resources/")
                                    : name.startsWith("source/src/test/")),
                            "Gói trộn thư mục kiểm thử.");
                    required.add(mavenLayout ? mavenProfile : priorProfile);
                }
                required.addAll(aliases.keySet());
            }
            require(entries.keySet().containsAll(Set.of(JAR, MANIFEST)) && entries.keySet().containsAll(aliases.values())
                            && required.stream().allMatch(name -> entries.containsKey("source/" + name)),
                    "ZIP thiếu tệp bàn giao bắt buộc.");
            for (String name : entries.keySet())
                require(name.equals(MANIFEST) || name.equals(JAR) || aliases.containsValue(name)
                                || name.startsWith("source/") && sourceAllowed(name.substring(7), legacy, oldest),
                        "ZIP có tệp ngoài danh mục: " + name);
            var hashes = new TreeMap<String, String>();
            for (var line : utf8(archiveBytes(zip, entries.get(MANIFEST))).lines().toList()) {
                int split = line.indexOf("  ");
                require(split == 64 && HEX.matcher(line.substring(0, split)).matches(), "Manifest không hợp lệ.");
                String name = line.substring(split + 2);
                require(hashes.putIfAbsent(name, line.substring(0, split)) == null, "Manifest có tệp trùng.");
            }
            var expectedNames = new TreeSet<>(entries.keySet());
            expectedNames.remove(MANIFEST);
            require(hashes.keySet().equals(expectedNames), "Manifest không liệt kê đúng toàn bộ ZIP.");
            for (var pair : hashes.entrySet()) {
                String name = pair.getKey();
                byte[] bytes = archiveBytes(zip, entries.get(name));
                require(hash(bytes).equals(pair.getValue()), "SHA-256 không khớp: " + name);
                if (!name.equals(JAR)) checkContent(name, bytes);
            }
            for (var alias : aliases.entrySet())
                require(Objects.equals(hashes.get(alias.getValue()), hashes.get("source/" + alias.getKey())),
                        "Launcher, hướng dẫn hoặc công cụ bên ngoài khác bản trong source.");
            Path jar = Files.createTempFile("goctin-checked-jar-", ".jar");
            try {
                Files.write(jar, archiveBytes(zip, entries.get(JAR)));
                checkJar(jar, archiveBytes(zip, entries.get("source/pom.xml")), null);
            } finally {
                Files.deleteIfExists(jar);
            }
            return new Report(hashes.get(JAR), hashes.size());
        }
    }

    private static void add(ZipOutputStream zip, String name, byte[] data) throws IOException {
        var entry = new ZipEntry(name);
        entry.setTimeLocal(LocalDateTime.of(1980, 1, 1, 0, 0));
        if (name.equals(JAR)) {
            var crc = new CRC32();
            crc.update(data);
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(data.length);
            entry.setCrc(crc.getValue());
        }
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
    }

    private static void setUnixModes(Path archive) throws IOException {
        try (var file = new RandomAccessFile(archive.toFile(), "rw")) {
            for (long offset : centralRecords(file)) {
                file.seek(offset + 28);
                int size = le16(file);
                file.seek(offset + 46);
                var bytes = new byte[size];
                file.readFully(bytes);
                int mode = "source/mvnw".equals(utf8(bytes)) ? 0100755 : 0100644;
                file.seek(offset + 5);
                file.writeByte(3); // creator operating system: Unix
                file.seek(offset + 40);
                file.writeShort(Short.reverseBytes((short) mode));
            }
        }
    }

    static Path makeBundle(Path source, Path build, Path output) throws IOException {
        Path root = absolute(source), stage = absolute(build), out = absolute(output);
        normal(root);
        normal(stage);
        var sourceFiles = buildMembers(root, true);
        var stageFiles = buildMembers(stage, false);
        var buildFiles = new TreeSet<>(sourceFiles);
        buildFiles.removeIf(name -> name.startsWith(".github/"));
        require(buildFiles.equals(stageFiles), "Danh sách tệp build không trùng giữa nguồn và thư mục stage.");
        for (String name : SUPPORT)
            if (Files.exists(root.resolve(name), LinkOption.NOFOLLOW_LINKS)) sourceFiles.add(name);
        require(sourceFiles.containsAll(REQUIRED), "Thiếu tệp nguồn bắt buộc.");
        Path jarPath = stage.resolve("target/" + JAR);
        byte[] jar = disk(stage, "target/" + JAR);
        String jarSha = hash(jar);
        checkJar(jarPath, disk(root, "pom.xml"), stage.resolve("target/classes"));
        require(jarSha.equals(hash(jarPath)), "JAR đổi trong lúc kiểm tra.");
        Path ancestor = out;
        while (!Files.exists(ancestor, LinkOption.NOFOLLOW_LINKS)) ancestor = ancestor.getParent();
        require(normal(ancestor).isDirectory(), "Thư mục đầu ra không hợp lệ.");
        Files.createDirectories(out);
        normal(out);
        Path destination = out.resolve("Goc-Tin-nhom-" + jarSha.substring(0, 12) + ".zip");
        require(!Files.exists(destination, LinkOption.NOFOLLOW_LINKS), "Gói đã tồn tại; không ghi đè.");
        Path candidate = Files.createTempFile(out, "goctin-", ".tmp");
        try {
            var hashes = new TreeMap<String, String>();
            var keys = new HashSet<String>();
            long bytesWritten = jar.length;
            try (var zip = new ZipOutputStream(Files.newOutputStream(candidate), UTF8)) {
                hashes.put(JAR, jarSha);
                add(zip, JAR, jar);
                for (String name : sourceFiles) {
                    byte[] data = disk(root, name);
                    if (stageFiles.contains(name))
                        require(Arrays.equals(data, disk(stage, name)), "Nguồn đã đổi sau build: " + name);
                    checkContent(name, data);
                    String entry = "source/" + name;
                    require(keys.add(pathKey(entry)), "Tên tệp trong nguồn bị trùng.");
                    hashes.put(entry, hash(data));
                    add(zip, entry, data);
                    bytesWritten += data.length;
                    String alias = ALIASES.get(name);
                    if (alias != null) {
                        hashes.put(alias, hashes.get(entry));
                        add(zip, alias, data);
                        bytesWritten += data.length;
                    }
                    require(bytesWritten <= MAX_TOTAL && hashes.size() < MAX_ENTRIES, "Gói vượt giới hạn.");
                }
                var manifest = new StringBuilder();
                hashes.forEach((name, sha) -> manifest.append(sha).append("  ").append(name).append('\n'));
                add(zip, MANIFEST, manifest.toString().getBytes(UTF8));
            }
            setUnixModes(candidate);
            checkBundle(candidate, null);
            // Same output directory; no REPLACE_EXISTING, so a concurrent sender cannot be overwritten.
            Files.move(candidate, destination);
            return destination;
        } finally {
            Files.deleteIfExists(candidate);
        }
    }


    record Comparison(int jarFiles, int jarDifferences, int sourceFiles, List<String> differences) {
        boolean matches() { return differences.isEmpty(); }
    }

    static Map<String, String> readManifest(Path root, String file) throws IOException {
        var entries = new TreeMap<String, String>();
        var keys = new HashSet<String>();
        for (String line : utf8(disk(root, file)).lines().toList()) {
            int split = line.indexOf("  ");
            require(split == 64, "Dòng checksum không hợp lệ: " + file);
            String sha = line.substring(0, split).toLowerCase(Locale.ROOT);
            String name = safeName(line.substring(split + 2));
            require(HEX.matcher(sha).matches() && keys.add(pathKey(name)), "Dòng checksum sai hoặc lặp: " + file);
            entries.put(name, sha);
        }
        require(!entries.isEmpty(), "Danh sách checksum trống: " + file);
        return entries;
    }

    static List<String> compareFiles(Path root, Map<String, String> hashes) throws IOException {
        var differences = new ArrayList<String>();
        for (var pair : hashes.entrySet()) {
            Path file = root;
            boolean missing = false;
            for (String part : pair.getKey().split("/")) {
                file = file.resolve(part);
                if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                    differences.add("THIẾU  " + pair.getKey());
                    missing = true;
                    break;
                }
                normal(file);
            }
            if (missing) continue;
            var attr = normal(file);
            require(attr.isRegularFile() && attr.size() <= MAX_FILE, "Tệp so sánh không thường hoặc quá lớn: " + pair.getKey());
            if (!hash(file).equals(pair.getValue())) differences.add("LỆCH   " + pair.getKey());
        }
        return differences;
    }

    static Comparison compare(Path snapshot, Path checkout) throws IOException {
        Path snap = absolute(snapshot), root = absolute(checkout);
        require(normal(snap).isDirectory() && normal(root).isDirectory(), "Cần hai đường dẫn thư mục tồn tại.");
        var jar = readManifest(snap, "SHA256SUMS.txt");
        var source = readManifest(snap, "SNAPSHOT_FILES_SHA256.txt");
        var differences = compareFiles(snap, jar);
        int jarMismatches = differences.size();
        differences.addAll(compareFiles(root, source));
        var build = new TreeSet<String>();
        for (String folder : List.of("src", ".mvn", ".github", "automation", "Others/automation",
                "Others/tests/java", "Others/tests/resources")) {
            Path sub = root.resolve(folder);
            if (!Files.exists(sub, LinkOption.NOFOLLOW_LINKS)) continue;
            Files.walkFileTree(sub, new SimpleFileVisitor<>() {
                @Override public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attrs) throws IOException {
                    normal(path);
                    return path.endsWith("__pycache__") ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path path, BasicFileAttributes attrs) throws IOException {
                    require(normal(path).isRegularFile(), "Tệp so sánh không thường.");
                    build.add(root.relativize(path).toString().replace(File.separatorChar, '/'));
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        build.removeAll(source.keySet());
        for (String path : build) differences.add("THÊM   " + path);
        return new Comparison(jar.size(), jarMismatches, source.size(), List.copyOf(differences));
    }


    static void usage(PrintStream out) {
        out.println("Góc Tin, Java 21: make [--root DIR] --stage DIR --output-dir DIR");
        out.println("Góc Tin, Java 21: check ZIP [--sha256 HEX]");
        out.println("Góc Tin, Java 21: compare SNAPSHOT CHECKOUT");
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 1 && (args[0].equals("--help") || args[0].equals("-h"))) {
            usage(out);
            return 0;
        }
        try {
            require(args.length > 0, "Cần lệnh make hoặc check.");
            if (args[0].equals("compare")) {
                require(args.length == 3, "Dùng compare SNAPSHOT CHECKOUT.");
                var result = compare(Path.of(args[1]), Path.of(args[2]));
                out.printf("JAR: %d/%d khớp SHA-256%n", result.jarFiles() - result.jarDifferences(), result.jarFiles());
                out.printf("Nguồn: %d tệp trong manifest, %d chênh lệch%n",
                        result.sourceFiles(), result.differences().size() - result.jarDifferences());
                result.differences().forEach(out::println);
                return result.matches() ? 0 : 1;
            }
            Path path;
            String expected = null;
            if (args[0].equals("make")) {
                var options = new HashMap<String, Path>();
                for (int i = 1; i < args.length; i += 2) {
                    require(i + 1 < args.length && Set.of("--root", "--stage", "--output-dir").contains(args[i]),
                            "Tham số make không hợp lệ.");
                    require(options.putIfAbsent(args[i], Path.of(args[i + 1])) == null, "Tham số make bị trùng.");
                }
                require(options.containsKey("--stage") && options.containsKey("--output-dir"), "Thiếu --stage hoặc --output-dir.");
                path = makeBundle(options.getOrDefault("--root", Path.of(".")), options.get("--stage"),
                        options.get("--output-dir"));
                out.println(path);
            } else {
                require(args[0].equals("check") && (args.length == 2 || args.length == 4 && args[2].equals("--sha256")),
                        "Tham số check không hợp lệ.");
                path = Path.of(args[1]);
                if (args.length == 4) expected = args[3].toLowerCase(Locale.ROOT);
            }
            var result = checkBundle(path, expected);
            out.println("PASS: " + result.files() + " tệp đúng SHA-256; JAR " + result.jarSha());
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("FAIL: " + e.getMessage());
            return 1;
        }
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }
}
