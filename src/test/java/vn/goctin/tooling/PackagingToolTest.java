package vn.goctin.tooling;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

import static org.junit.jupiter.api.Assertions.*;

class PackagingToolTest {
    @TempDir Path home;
    Path source;
    Path stage;
    Path out;
    byte[] pom = "<project/>".getBytes(StandardCharsets.UTF_8);
    final String app = "vn/goctin/GocTinApplication.class";

    @BeforeEach void setUp() throws IOException {
        // The CI host can place its own trusted Temp root behind a volume alias.
        // Real fixtures live below its physical path, while test-created links remain untrusted.
        home = home.toRealPath();
        source = Files.createDirectory(home.resolve("Góc Tin nguồn"));
        stage = Files.createDirectory(home.resolve("Góc Tin build"));
        out = home.resolve("Góc Tin bàn giao");
        for (String name : Set.of("pom.xml", "mvnw", "mvnw.cmd", ".mvn/wrapper/maven-wrapper.properties",
                "src/main/java/vn/goctin/GocTinApplication.java", "src/test/resources/application-test.yml",
                DongGoiNhom.HELPER)) {
            String content = name.equals("pom.xml") ? new String(pom, StandardCharsets.UTF_8) : name;
            write(source, name, content);
            write(stage, name, content);
        }
        for (String name : Set.of("README.md", DongGoiNhom.GUIDE, "CHAY_HO_SO.cmd", DongGoiNhom.DEMO_SOURCE))
            write(source, name, name);
        write(source, ".github/workflows/java-ci.yml", "name: fixture");
        write(source, ".github/ISSUE_TEMPLATE/change.md", "change plan");
        write(source, ".env.example", "SERVER_PORT=8080\nYOUTUBE_API_KEY=\n");
        write(source, "client_secret_unsafe.json", "skip");
        write(source, "target/demo/data/local.mv.db", "skip");
        write(source, "MO_GOC_TIN_CA_NHAN.cmd", "skip");
        write(source, "docs/khong_chia_se.md", "skip");
        makeJar(null, pom);
        write(stage, "target/classes/" + app, "fixture");
    }

    void write(Path root, String name, String text) throws IOException {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    void zip(ZipOutputStream out, String name, byte[] data) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(data);
        out.closeEntry();
    }

    void makeJar(String extra, byte[] embeddedPom) throws IOException {
        Path jar = stage.resolve("target/" + DongGoiNhom.JAR);
        Files.createDirectories(jar.getParent());
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip(zip, "META-INF/MANIFEST.MF",
                    "Build-Jdk-Spec: 21\r\nStart-Class: vn.goctin.GocTinApplication\r\n".getBytes(StandardCharsets.UTF_8));
            zip(zip, "META-INF/maven/vn.goctin/goc-tin/pom.xml", embeddedPom);
            zip(zip, DongGoiNhom.CLASSES + app, "fixture".getBytes(StandardCharsets.UTF_8));
            if (extra != null) zip(zip, extra, "input".getBytes(StandardCharsets.UTF_8));
        }
    }

    Path pack() throws IOException { return DongGoiNhom.makeBundle(source, stage, out); }

    void rejects(String reason) {
        var failure = assertThrows(IllegalArgumentException.class, this::pack);
        assertTrue(failure.getMessage().contains(reason), failure.getMessage());
    }

    void noRelease() throws IOException {
        if (!Files.exists(out)) return;
        try (var files = Files.list(out)) {
            assertEquals(0, files.count(), "A failed build must not leave a partial ZIP.");
        }
    }

    @Test void packageIsPortableExcludesPrivateDataAndIsReproducible() throws IOException {
        Path file = pack();
        byte[] bytes = Files.readAllBytes(file);
        var verified = DongGoiNhom.checkBundle(file, DongGoiNhom.hash(bytes));
        try (var zip = new ZipFile(file.toFile())) {
            assertEquals(verified.files() + 1, zip.size());
            assertNotNull(zip.getEntry(DongGoiNhom.JAR));
            assertNotNull(zip.getEntry(DongGoiNhom.VERIFY_TOOL));
            assertNotNull(zip.getEntry("source/.github/workflows/java-ci.yml"));
            assertNotNull(zip.getEntry("source/.github/ISSUE_TEMPLATE/change.md"));
            assertNotNull(zip.getEntry(DongGoiNhom.GETTING_STARTED));
            assertTrue(zip.stream().noneMatch(e -> e.getName().matches(".*(khong_chia_se|local\\.mv\\.db|client_secret|MO_GOC_TIN_CA_NHAN).*")));
        }
        rejects("đã tồn tại");
        assertArrayEquals(bytes, Files.readAllBytes(DongGoiNhom.makeBundle(source, stage, home.resolve("second"))));
    }

    @Test void optionalModernToolsMayBeOmittedButMustMatchWhenPresent() throws IOException {
        // The default fixture has the application and Maven files, but no optional tool subtrees.
        assertFalse(Files.exists(source.resolve("tools")));
        assertTrue(Files.isRegularFile(pack()));
        String file = "tools/browser-checks/check_fixture.py";
        write(source, file, "pass");
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> DongGoiNhom.makeBundle(source, stage, home.resolve("missing-tool")))
                .getMessage().contains("Danh sách tệp build"));
        write(stage, file, "different");
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> DongGoiNhom.makeBundle(source, stage, home.resolve("mismatched-tool")))
                .getMessage().contains("Nguồn đã đổi"));
        write(stage, file, "pass");
        for (String extra : List.of("tools/bench/Runner.java", "tools/browser-qa/src/test/resources/demo.sql")) {
            write(source, extra, "fixture");
            write(stage, extra, "fixture");
        }
        Path current = DongGoiNhom.makeBundle(source, stage, home.resolve("matching-tools"));
        try (var zip = new ZipFile(current.toFile())) {
            assertNotNull(zip.getEntry("source/" + file));
            assertNotNull(zip.getEntry("source/tools/bench/Runner.java"));
            assertNotNull(zip.getEntry("source/tools/browser-qa/src/test/resources/demo.sql"));
        }
    }

    @Test void missingRequiredTreeRemainsAnError() throws IOException {
        Files.move(stage.resolve("src/test"), stage.resolve("tests-moved"));
        var failure = assertThrows(NoSuchFileException.class, this::pack);
        assertTrue(failure.getFile().endsWith(Path.of("src/test").toString()));
        noRelease();
    }

    @Test void rejectsFilesystemLinksAndDescendantsButAcceptsRealDirectory() throws Exception {
        Path real = Files.createDirectory(home.resolve("Tệp nguồn thật"));
        Path link = home.resolve("Thư mục liên kết");
        write(real, "fixture.txt", "harmless");
        assertTrue(DongGoiNhom.normal(real).isDirectory());
        assertTrue(DongGoiNhom.normal(real.resolve("fixture.txt")).isRegularFile());
        try {
            if (System.getProperty("os.name").startsWith("Windows")) {
                // Junction creation does not require the developer-mode privilege for symlinks.
                Process command = new ProcessBuilder("cmd.exe", "/d", "/c", "mklink", "/J",
                        link.toString(), real.toString()).redirectErrorStream(true).start();
                boolean finished = command.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
                if (!finished) command.destroyForcibly();
                assertTrue(finished, "mklink junction timed out");
                assertEquals(0, command.exitValue(), "mklink junction failed");
            } else {
                Files.createSymbolicLink(link, real);
            }
            assertThrows(IOException.class, () -> DongGoiNhom.normal(link));
            assertThrows(IOException.class, () -> DongGoiNhom.normal(link.resolve("fixture.txt")));
        } finally {
            Files.deleteIfExists(link);
        }
        assertTrue(Files.exists(real.resolve("fixture.txt")));
    }

    @Test void modernArchiveDoesNotAcceptRetiredAutomationPaths() throws IOException {
        Path original = pack();
        String oldPath = "source/Others/automation/verify.py";
        Path added = home.resolve("modern-with-legacy-extra.zip");
        try (var input = new ZipFile(original.toFile());
             var output = new ZipOutputStream(Files.newOutputStream(added))) {
            for (var entry : Collections.list(input.entries())) {
                try (InputStream content = input.getInputStream(entry)) {
                    zip(output, entry.getName(), content.readAllBytes());
                }
            }
            zip(output, oldPath, "pass".getBytes(StandardCharsets.UTF_8));
        }
        var failure = assertThrows(IllegalArgumentException.class, () -> DongGoiNhom.checkBundle(added, null));
        assertTrue(failure.getMessage().endsWith(oldPath), failure.getMessage());
    }

    @Test void rejectsSourceContentAndFileSetDrift() throws IOException {
        String file = "src/test/resources/application-test.yml";
        write(stage, file, "different");
        rejects("Nguồn đã đổi");
        write(stage, file, file);
        write(stage, "src/main/java/vn/goctin/Extra.java", "class Extra{}");
        rejects("Danh sách tệp build");
        noRelease();
    }

    @Test void rejectsCredentialDatabaseAndUnknownNames() throws IOException {
        for (String name : List.of("client_secret_example.json", "local.mv.db", "unapproved.zip")) {
            String file = "src/test/resources/" + name;
            write(source, file, "fixture");
            rejects(name.endsWith("zip") ? "ngoài danh mục" : "bí mật");
            Files.delete(source.resolve(file));
        }
        noRelease();
    }

    @Test void rejectsEmbeddedCredentialPatternsWithoutEchoingThem() throws IOException {
        String fake = "AIza" + "X".repeat(35);
        write(source, "README.md", fake);
        var failure = assertThrows(IllegalArgumentException.class, this::pack);
        assertTrue(failure.getMessage().contains("token thật"));
        assertFalse(failure.getMessage().contains(fake));
        noRelease();
    }

    @Test void rejectsNonblankLocalValuesInEnvTemplate() throws IOException {
        write(source, ".env.example", "YOUTUBE_API_KEY=local-only\n");
        rejects("giá trị cá nhân");
        noRelease();
    }

    @Test void rejectsStaleJarMetadataEmbeddedDbAndDivergentClass() throws IOException {
        makeJar(null, new byte[]{1, 2});
        rejects("pom.xml");
        makeJar(DongGoiNhom.CLASSES + "local.mv.db", pom);
        rejects("bí mật");
        makeJar(null, pom);
        write(stage, "target/classes/" + app, "different class bytes");
        rejects("khác lớp/tài nguyên");
        noRelease();
    }

    @Test void rejectsTamperingUnexpectedEntriesAndWrongWholeZipSha() throws IOException {
        Path original = pack();
        assertThrows(IllegalArgumentException.class, () -> DongGoiNhom.checkBundle(original, "a".repeat(64)));
        Path tampered = out.resolve("tampered.zip");
        Path outsider = out.resolve("extra.zip");
        copyWithChanges(original, tampered, false);
        copyWithChanges(original, outsider, true);
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> DongGoiNhom.checkBundle(tampered, null)).getMessage().contains("SHA-256 không khớp"));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> DongGoiNhom.checkBundle(outsider, null)).getMessage().contains("ngoài danh mục"));
    }

    private void copyWithChanges(Path original, Path newPath, boolean extra) throws IOException {
        try (var input = new ZipFile(original.toFile());
             var output = new ZipOutputStream(Files.newOutputStream(newPath))) {
            for (var entry : Collections.list(input.entries())) {
                byte[] bytes = !extra && entry.getName().equals(DongGoiNhom.GETTING_STARTED)
                        ? new byte[]{3, 4, 5} : input.getInputStream(entry).readAllBytes();
                zip(output, entry.getName(), bytes);
            }
            if (extra) zip(output, "extra.bin", new byte[]{3});
        }
    }

    @Test void rejectsUnixSymlinkEvenWhenZipNamesAndContentAreUnchanged() throws IOException {
        Path file = pack();
        try (var archive = new RandomAccessFile(file.toFile(), "rw")) {
            long first = DongGoiNhom.centralRecords(archive).getFirst();
            archive.seek(first + 5);
            archive.writeByte(3);
            archive.seek(first + 40);
            archive.writeShort(Short.reverseBytes((short) 0120777));
        }
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> DongGoiNhom.checkBundle(file, null)).getMessage().contains("liên kết tượng trưng"));
    }

    @Test void rejectsWindowsAndZipTraversalPaths() {
        for (String name : List.of("../secret", "/etc/passwd", "source/../../README", "C:/evil",
                "source/AUX.txt", "source/COM1.js", "source/end.", "source/./name", "source//name",
                "source/.git/config", "source\\evil")) {
            assertThrows(IllegalArgumentException.class, () -> DongGoiNhom.safeName(name), name);
        }
    }

    @Test void helpAndInvalidCommandHaveUsableExitCodes() {
        var output = new ByteArrayOutputStream();
        var sink = new PrintStream(output, true, StandardCharsets.UTF_8);
        assertEquals(0, DongGoiNhom.run(new String[]{"--help"}, sink, sink));
        assertTrue(output.toString(StandardCharsets.UTF_8).contains("--stage"));
        assertEquals(1, DongGoiNhom.run(new String[]{"make", "--stage", "."}, sink, sink));
        assertTrue(output.toString(StandardCharsets.UTF_8).contains("FAIL:"));
    }

    @Test void checksHistoricalSnapshotAndReportsAddedMissingAndChangedFiles() throws IOException {
        Path checkpoint = Files.createDirectory(home.resolve("Đối chiếu"));
        Path repo = Files.createDirectory(home.resolve("Nguồn đối chiếu"));
        String target = "fixture.jar";
        var good = "good fixture";
        String digest = DongGoiNhom.hash(good.getBytes(StandardCharsets.UTF_8));
        write(checkpoint, target, good);
        write(checkpoint, "SHA256SUMS.txt", digest + "  " + target + "\n");
        write(checkpoint, "SNAPSHOT_FILES_SHA256.txt", digest + "  src/main/app.txt\n" + digest + "  pom.xml\n");
        write(repo, "src/main/app.txt", good);
        write(repo, "pom.xml", good);
        assertTrue(DongGoiNhom.compare(checkpoint, repo).matches());
        write(checkpoint, target, "wrong jar");
        Files.delete(repo.resolve("pom.xml"));
        write(repo, "src/main/extra.txt", "extra");
        var result = DongGoiNhom.compare(checkpoint, repo);
        assertFalse(result.matches());
        assertEquals(1, result.jarDifferences());
        assertEquals(List.of("LỆCH   fixture.jar", "THIẾU  pom.xml", "THÊM   src/main/extra.txt"), result.differences());
        write(checkpoint, "SHA256SUMS.txt", digest + "  ../fixture.jar\n");
        assertThrows(IllegalArgumentException.class, () -> DongGoiNhom.compare(checkpoint, repo));
    }


    @Test void checksHistoricalLayoutsWithoutExecutingPython() throws IOException {
        for (String layout : List.of("original", "others", "maven", "mixed")) {
            boolean oldest = layout.equals("original");
            Path archive = home.resolve("legacy-" + layout + ".zip");
            var entries = new TreeMap<String, byte[]>();
            entries.put(DongGoiNhom.JAR, Files.readAllBytes(stage.resolve("target").resolve(DongGoiNhom.JAR)));
            var required = new TreeSet<>(DongGoiNhom.REQUIRED);
            required.removeAll(Set.of(DongGoiNhom.HELPER, DongGoiNhom.GUIDE, "src/test/resources/application-test.yml"));
            required.add(oldest ? "automation/verify.py" : "Others/automation/verify.py");
            required.add(oldest ? "automation/backlog.json" : "Others/automation/backlog.json");
            required.add("PROMPT_TU_DONG.txt");
            if (layout.equals("others") || layout.equals("mixed"))
                required.add("Others/tests/resources/application-test.yml");
            if (layout.equals("maven") || layout.equals("mixed"))
                required.add("src/test/resources/application-test.yml");
            var aliases = DongGoiNhom.aliases(true, oldest);
            required.addAll(aliases.keySet());
            for (String name : required) {
                byte[] data = name.equals("pom.xml") ? pom : name.getBytes(StandardCharsets.UTF_8);
                entries.put("source/" + name, data);
                if (aliases.containsKey(name)) entries.put(aliases.get(name), data);
            }
            var checksums = new StringBuilder();
            entries.forEach((name, data) -> checksums.append(DongGoiNhom.hash(data)).append("  ").append(name).append('\n'));
            entries.put(DongGoiNhom.MANIFEST, checksums.toString().getBytes(StandardCharsets.UTF_8));
            try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
                for (var pair : entries.entrySet()) zip(zip, pair.getKey(), pair.getValue());
            }
            if (layout.equals("mixed")) {
                assertTrue(assertThrows(IllegalArgumentException.class,
                        () -> DongGoiNhom.checkBundle(archive, null)).getMessage().contains("trộn thư mục"));
            } else {
                assertEquals(entries.size() - 1, DongGoiNhom.checkBundle(archive, null).files());
            }
        }
    }

}
