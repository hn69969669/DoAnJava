package vn.goctin.browserqa;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class LocalApp implements AutoCloseable {
    enum Mode {
        DEMO("CHAY_DEMO.cmd"), NORMAL("CHAY_THUONG.cmd"),
        PERSONAL("MO_GOC_TIN_CA_NHAN.cmd"), PORTABLE("chay-goc-tin.cmd");
        final String launcher;
        Mode(String launcher) { this.launcher = launcher; }
    }

    private final Process child;
    final String origin;
    private final Path log;
    private final Path root;
    private final Path temp;

    private LocalApp(Process child, String origin, Path log, Path root, Path temp) {
        this.child = child;
        this.origin = origin;
        this.log = log;
        this.root = root;
        this.temp = temp;
    }

    static int freePort() throws IOException {
        try (var socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        }
    }

    static LocalApp start(Path root, Path temp, Mode mode, int port) throws Exception {
        return start(root, temp, mode, port, Map.of());
    }

    static LocalApp startWithLocalTranslation(Path root, Path temp, int port, int translatorPort,
                                              Path fixtureMigrations) throws Exception {
        var migrations = fixtureMigrations.toAbsolutePath().normalize();
        if (translatorPort < 1 || translatorPort > 65535 || translatorPort == port ||
                !migrations.startsWith(temp.toAbsolutePath().normalize()) || !Files.isDirectory(migrations)) {
            throw new IllegalArgumentException("Translation QA requires a separate loopback port and test migrations");
        }
        return start(root, temp, Mode.NORMAL, port, Map.of(
            "APP_TRANSLATION_ENABLED", "true",
            "GOCTIN_TRANSLATION_PROVIDER", "libretranslate",
            "GOCTIN_TRANSLATION_LIBRE_URL", "http://127.0.0.1:" + translatorPort + "/translate",
            "SPRING_FLYWAY_LOCATIONS", "classpath:db/migration,filesystem:" + migrations.toString().replace('\\', '/')));
    }

    private static LocalApp start(Path root, Path temp, Mode mode, int port, Map<String, String> overrides) throws Exception {
        var jar = root.resolve(Files.isRegularFile(root.resolve("pom.xml"))
            ? "target/goc-tin-0.1.0-SNAPSHOT.jar" : "goc-tin-0.1.0-SNAPSHOT.jar");
        if (!Files.isRegularFile(jar)) throw new IOException("Hãy build hoặc giải nén bộ chạy trước: " + jar);
        Files.createDirectories(temp);
        Path log = Files.createTempFile(temp, "launch-", ".log");
        var app = new LocalApp(process(root, temp, mode, port, log, overrides).start(), "http://127.0.0.1:" + port, log, root, temp);
        try {
            app.ready();
            return app;
        } catch (Exception e) {
            app.close();
            throw e;
        }
    }

    void assertBusyPortRefused(int port) throws Exception {
        var secondLog = Files.createTempFile(temp, "busy-", ".log");
        Process second = process(root, temp, Mode.NORMAL, port, secondLog, Map.of()).start();
        try {
            second.getOutputStream().close();
            if (!second.waitFor(15, TimeUnit.SECONDS) || second.exitValue() == 0
                || !Files.readString(secondLog, StandardCharsets.ISO_8859_1).contains("cong dang ban")) {
                throw new AssertionError("Trình chạy không từ chối cổng đang bận");
            }
        } finally {
            stop(second);
        }
    }

    private static ProcessBuilder process(Path root, Path temp, Mode mode, int port, Path log,
                                          Map<String, String> overrides) {
        var builder = new ProcessBuilder("cmd.exe", "/d", "/c", mode.launcher)
            .directory(root.toFile()).redirectErrorStream(true).redirectOutput(log.toFile());
        var env = builder.environment();
        env.keySet().removeIf(key -> {
            var upper = key.toUpperCase(Locale.ROOT);
            return upper.startsWith("APP_") || upper.startsWith("SPRING_") || upper.startsWith("SERVER_")
                || upper.startsWith("YOUTUBE_") || upper.startsWith("GOCTIN_")
                || upper.equals("JAVA_TOOL_OPTIONS") || upper.equals("JDK_JAVA_OPTIONS") || upper.equals("_JAVA_OPTIONS");
        });
        env.put("JAVA_TOOL_OPTIONS", "-XX:ActiveProcessorCount=2 -Xmx512m -XX:+UseSerialGC");
        env.putAll(Map.of(
            "JAVA_HOME", System.getProperty("java.home"),
            "SERVER_PORT", Integer.toString(port),
            "APP_DATA_ROOT", temp.toString(),
            "LOCALAPPDATA", temp.toString(),
            "APP_OPEN_BROWSER", "false",
            "APP_SYNC_SCHEDULED_ENABLED", "false",
            "APP_YOUTUBE_PUBLIC_SYNC_ENABLED", "false",
            "APP_TRANSLATION_ENABLED", "false",
            "GOCTIN_YOUTUBE_SYNC_ENABLED", "false",
            "APP_YOUTUBE_API_KEY_FILE", temp.resolve("ui-test-key").toString()));
        env.putAll(overrides);
        return builder;
    }

    private void ready() throws InterruptedException, IOException {
        child.getOutputStream().close();
        try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build()) {
            var request = HttpRequest.newBuilder(URI.create(origin + "/sources")).timeout(Duration.ofSeconds(2)).build();
            long end = System.nanoTime() + Duration.ofSeconds(150).toNanos();
            do {
                if (!child.isAlive()) throw new IOException("Trình chạy đã dừng; xem " + log);
                try {
                    if (Files.readString(log, StandardCharsets.ISO_8859_1).contains("Started GocTinApplication")
                        && http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200) {
                        return;
                    }
                } catch (IOException ignored) {
                    // The loopback endpoint may not yet accept requests.
                }
                Thread.sleep(200);
            } while (System.nanoTime() < end);
        }
        throw new IOException("Hết thời gian chờ Góc Tin; xem " + log);
    }

    private static void stop(Process process) {
        var children = process.descendants().sorted(Comparator.comparingLong(ProcessHandle::pid).reversed()).toList();
        boolean closing = false;
        for (var item : children) if (item.isAlive()) closing = item.destroy() || closing;
        if (closing) {
            try {
                process.waitFor(4, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
        for (var item : children) if (item.isAlive()) item.destroyForcibly();
        if (process.isAlive()) process.destroyForcibly();
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) throw new IllegalStateException("Không dừng được phiên QA");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        stop(child);
    }
}
