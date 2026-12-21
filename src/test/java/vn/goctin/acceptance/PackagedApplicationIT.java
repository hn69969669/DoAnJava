package vn.goctin.acceptance;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises the repackaged jar over loopback, without touching user storage or live feeds. */
class PackagedApplicationIT {
    @TempDir Path work;
    private static final Pattern TOMCAT_PORT = Pattern.compile("Tomcat started on port (\\d+)");

    @BeforeEach
    void stagePackagedJar() throws IOException {
        Path jar = Path.of(System.getProperty("goctin.acceptance.jar")).toAbsolutePath();
        assertTrue(Files.isRegularFile(jar), "Run Maven verify to build the packaged jar");
        // Windows launcher argv can lose non-ANSI checkout characters. Keep the exact JAR
        // in the test directory and use a relative ASCII name from the process working directory.
        Files.copy(jar, work.resolve("app.jar"));
    }

    @Test
    void demoWorkflowSurvivesRestartAndNormalModeDoesNotExposeDemoOrPublicSync() throws Exception {
        List<String> ids;
        List<String> videos;
        String session;
        try (Server demo = start("demo", null, browser(new CookieManager()))) {
            String sources = demo.get("/sources");
            assertTrue(sources.contains("Dữ liệu mô phỏng"));
            assertEquals(2, attrs(sources, "data-source-id").size());
            assertTrue(attrs(demo.get("/"), "data-item-id").isEmpty());
            followSources(demo, sources);
            for (int i = 0; i < 2; i++) {
                demo.post("/sources/sync", Map.of());
                String page = demo.get("/");
                assertEquals(4, attrs(page, "data-item-id").size());
                assertEquals(1, Jsoup.parse(page).select("[data-item-id]").stream()
                        .filter(el -> el.text().contains("Thực hành Java với dữ liệu RSS")).count());
                assertTrue(page.contains("Bản tin mẫu · Công nghệ"));
                assertTrue(page.contains("Bản tin mẫu · Trang chủ"));
            }
            demo.post("/filters", Map.of("include", "Java", "exclude", "khuyến mãi"));
            ids = attrs(demo.get("/"), "data-item-id");
            assertEquals(1, ids.size());
            assertTrue(demo.post("/filters", Map.of("include", "x".repeat(121), "exclude", ""))
                    .contains("Bộ lọc trước đó vẫn được giữ."));
            assertEquals(ids, attrs(demo.get("/"), "data-item-id"));
            demo.post("/items/" + ids.getFirst() + "/state",
                    Map.of("field", "saved", "value", "true", "view", "feed"));
            assertEquals(ids, attrs(demo.get("/saved"), "data-item-id"));
            String opened = demo.post("/sessions", Map.of("size", "5"));
            assertEquals(List.of("OPEN"), attrs(opened, "data-session-status"));
            assertTrue(opened.contains("0/1"));
            session = attrs(opened, "data-session-id").getFirst();
            videos = attrs(demo.post("/videos/sync", Map.of()), "data-video-id");
            assertEquals(2, videos.size());
            String refreshed = demo.post("/videos/sync", Map.of());
            assertTrue(refreshed.contains("Đã cập nhật 2 video."));
            assertEquals(videos, attrs(refreshed, "data-video-id"));
        }
        try (Server restarted = start("demo", null, browser(new CookieManager()))) {
            assertEquals(ids, attrs(restarted.get("/"), "data-item-id"));
            assertEquals(ids, attrs(restarted.get("/saved"), "data-item-id"));
            assertEquals(List.of(session), attrs(restarted.get("/sessions"), "data-session-id"));
            assertEquals(videos, attrs(restarted.get("/videos"), "data-video-id"));
            String finished = restarted.post("/sessions/" + session + "/action",
                    Map.of("position", "0", "action", "READ"));
            assertEquals(List.of("COMPLETED"), attrs(finished, "data-session-status"));
            assertTrue(finished.contains("1/1"));
        }
        try (Server normal = start("default", null, browser(new CookieManager()))) {
            String sources = normal.get("/sources");
            List<String> publishers = List.of("VnExpress", "Thanh Niên", "Dân trí", "Nhân Dân",
                    "NASA", "NIST", "NOAA");
            assertEquals(publishers.size(), attrs(sources, "data-source-id").size());
            publishers.forEach(name -> assertTrue(sources.contains(name), name));
            assertFalse(sources.contains("Dữ liệu mô phỏng"));
            assertTrue(attrs(normal.get("/"), "data-item-id").isEmpty());
            String video = normal.get("/videos");
            assertTrue(video.contains("Kênh đã đăng ký"));
            assertTrue(attrs(video, "data-video-id").isEmpty());
            for (String removed : List.of("/videos/sync", "/videos/api-key", "Channel ID")) {
                assertFalse(video.contains(removed), removed);
            }
            assertEquals(404, normal.postResponse("/videos/sync",
                    Map.of("channel", "UC0000000000000000000000")).statusCode());
            for (String deferred : List.of("Chưa xác minh RSS", "Chờ phê duyệt API",
                    "Chưa cấu hình quyền và ngân sách")) {
                assertTrue(sources.contains(deferred), deferred);
            }
        }
    }

    @Test
    void separatesNamedLibrariesAcrossProcessesProfilesAndBrowserState() throws Exception {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        HttpClient browser = browser(cookies);
        Path legacy = work.resolve("data/libraries/library-hoc-tap/demo.mv.db");
        Files.createDirectories(legacy.getParent());
        Files.writeString(legacy, "legacy", UTF_8);
        List<String> ids;
        List<String> sessions;
        try (Server study = start("demo", "hoc-tap", browser)) {
            String sources = study.get("/sources");
            assertTrue(sources.contains("Hồ sơ · hoc-tap"));
            assertStorageScope(sources, "demo.hoc-tap");
            followSources(study, sources);
            study.post("/sources/sync", Map.of());
            ids = attrs(study.get("/"), "data-item-id");
            assertEquals(4, ids.size());
            study.post("/items/" + ids.getFirst() + "/state",
                    Map.of("field", "saved", "value", "true", "view", "feed"));
            study.post("/filters", Map.of("include", "Java", "exclude", "khuyến mãi"));
            Map<String, String> custom = new LinkedHashMap<>(Map.of("size", "6", "sources",
                    String.join(",", attrs(sources, "data-source-id")), "include", "JavaScript", "exclude", ""));
            custom.put("preview", "true");
            String preview = study.post("/sessions", custom);
            List<String> previewIds = attrs(preview, "data-preview-id");
            assertEquals(1, previewIds.size());
            assertTrue(preview.contains("JavaScript cho trang đọc tin"));
            custom.put("include", "");
            assertEquals(ids, attrs(study.post("/sessions", custom), "data-preview-id"));
            assertEquals(1, attrs(study.get("/"), "data-item-id").size(), "Preview must not overwrite filters");
            custom.put("include", "JavaScript");
            custom.remove("preview");
            String started = study.post("/sessions", custom);
            assertEquals(previewIds, attrs(started, "data-current-id"));
            sessions = attrs(started, "data-session-id");
            assertEquals(1, sessions.size());
            study.post("/filters", Map.of("include", "", "exclude", ""));
            String studyCookie = cookie(cookies, "GOCTIN2-demo-hoc-tap");
            try (Server other = start("demo", "ca-nhan", browser)) {
                assertStorageScope(other.get("/sources"), "demo.ca-nhan");
                assertEmptyLibrary(other);
                other.post("/filters", Map.of("include", "không khớp", "exclude", ""));
                assertEquals(ids.subList(0, 1), attrs(study.get("/saved"), "data-item-id"));
                assertEquals(studyCookie, cookie(cookies, "GOCTIN2-demo-hoc-tap"));
                assertNotEquals("", cookie(cookies, "GOCTIN2-demo-ca-nhan"));
            }
        }
        try (Server normal = start("default", "hoc-tap", browser)) {
            assertStorageScope(normal.get("/sources"), "normal.hoc-tap");
            assertEmptyLibrary(normal);
            assertNotEquals("", cookie(cookies, "GOCTIN2-normal-hoc-tap"));
        }
        try (Server reopened = start("demo", "hoc-tap", browser)) {
            assertEquals(ids, attrs(reopened.get("/"), "data-item-id"));
            assertEquals(ids.subList(0, 1), attrs(reopened.get("/saved"), "data-item-id"));
            assertEquals(sessions, attrs(reopened.get("/sessions"), "data-session-id"));
        }
        try (Server personal = start("personal", "hoc-tap", browser)) {
            String page = personal.get("/sources");
            assertTrue(page.contains("Cá nhân"));
            assertStorageScope(page, "personal.hoc-tap");
            assertEmptyLibrary(personal);
            assertNotEquals("", cookie(cookies, "GOCTIN2-personal-hoc-tap"));
        }
        assertEquals("legacy", Files.readString(legacy, UTF_8));
        try (var files = Files.walk(work)) {
            assertEquals(Set.of("data/v2/demo/library-hoc-tap/goctin.mv.db",
                            "data/v2/demo/library-ca-nhan/goctin.mv.db",
                            "data/v2/normal/library-hoc-tap/goctin.mv.db",
                            "data/v2/personal/library-hoc-tap/goctin.mv.db"),
                    files.filter(path -> !path.equals(legacy) && path.toString().endsWith(".mv.db"))
                            .map(work::relativize).map(path -> path.toString().replace('\\', '/'))
                            .collect(Collectors.toSet()));
        }
    }

    private static void assertStorageScope(String html, String scope) {
        assertEquals(List.of("goctin.v2." + scope + "."), attrs(html, "data-library-storage"));
    }

    private static String cookie(CookieManager manager, String name) {
        return manager.getCookieStore().getCookies().stream().filter(c -> c.getName().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError("Missing cookie " + name)).getValue();
    }

    private static void assertEmptyLibrary(Server server) throws Exception {
        assertTrue(attrs(server.get("/"), "data-item-id").isEmpty());
        assertTrue(attrs(server.get("/saved"), "data-item-id").isEmpty());
        assertTrue(attrs(server.get("/sessions"), "data-session-id").isEmpty());
    }

    private static void followSources(Server server, String sources) throws Exception {
        for (String id : attrs(sources, "data-source-id")) {
            server.post("/sources/" + id + "/follow", Map.of("following", "true"));
        }
    }

    private static List<String> attrs(String html, String attr) {
        return Jsoup.parse(html).select("[" + attr + "]").eachAttr(attr);
    }

    private Server start(String profile, String library, HttpClient browser) throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows") ? "java.exe" : "java");
        String mode = profile.equals("default") ? "normal" : profile;
        var args = new ArrayList<>(List.of(java.toString(), "-XX:ActiveProcessorCount=2", "-Xmx384m", "-jar", "app.jar",
                "--spring.profiles.active=" + profile, "--server.port=0", "--server.address=127.0.0.1",
                "--app.sync.scheduled-enabled=false", "--GOCTIN_YOUTUBE_SYNC_ENABLED=false",
                "--app.youtube.public-sync-enabled=false", "--app.open-browser=false",
                "--app.translation.enabled=false", "--app.youtube.api-key-file=./missing-api-key"));
        if (library == null) {
            args.add("--spring.datasource.url=jdbc:h2:file:./" + mode + ";WRITE_DELAY=0");
        } else {
            args.add("--app.library=" + library);
            args.add("--app.data-root=./data/v2");
        }
        var builder = new ProcessBuilder(args).directory(work.toFile()).redirectErrorStream(true);
        builder.environment().keySet().removeIf(PackagedApplicationIT::applicationEnvironment);
        builder.environment().put("GOCTIN_YOUTUBE_SYNC_ENABLED", "false");
        var server = new Server(builder.start(), browser);
        try {
            server.awaitReady();
            return server;
        } catch (Exception | AssertionError failure) {
            server.close();
            throw failure;
        }
    }

    private static boolean applicationEnvironment(String name) {
        String key = name.toUpperCase(Locale.ROOT);
        return key.startsWith("SPRING_") || key.startsWith("APP_") || key.startsWith("SERVER_")
                || key.startsWith("GOCTIN_") || key.equals("YOUTUBE_API_KEY");
    }

    private static HttpClient browser(CookieManager cookies) {
        cookies.setCookiePolicy(CookiePolicy.ACCEPT_ALL);
        return HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NORMAL).proxy(new ProxySelector() {
                    @Override public List<Proxy> select(URI uri) {
                        if (!"127.0.0.1".equals(uri.getHost())) {
                            throw new IllegalArgumentException("Packaged acceptance uses loopback only");
                        }
                        return List.of(Proxy.NO_PROXY);
                    }
                    @Override public void connectFailed(URI uri, SocketAddress address, IOException failure) { }
                }).build();
    }

    private static final class Server implements AutoCloseable {
        private final Process process;
        private final HttpClient browser;
        private final Thread output;
        private volatile int port;
        private volatile boolean started;
        private volatile String startupError = "";
        private URI base;

        private Server(Process process, HttpClient browser) {
            this.process = process;
            this.browser = browser;
            output = Thread.ofVirtual().name("goctin-acceptance-output").start(() -> {
                // Drain the pipe, but do not write a file that antivirus or Windows can keep locked.
                try (var reader = process.inputReader(UTF_8)) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        var match = TOMCAT_PORT.matcher(line);
                        if (match.find()) port = Integer.parseInt(match.group(1));
                        if (line.contains("Started GocTinApplication")) started = true;
                        String text = line.strip();
                        if (text.startsWith("Error:") || text.startsWith("Caused by:")
                                || line.contains("Exception:") || line.contains(" ERROR ")) startupError = text;
                    }
                } catch (IOException closed) {
                    if (process.isAlive()) startupError = "Could not read child output";
                }
            });
        }

        private void awaitReady() throws Exception {
            long deadline = System.nanoTime() + Duration.ofSeconds(120).toNanos();
            while (process.isAlive() && System.nanoTime() < deadline) {
                if (port > 0 && started) {
                    base = URI.create("http://127.0.0.1:" + port + "/");
                    try {
                        var request = request("/sources", Duration.ofSeconds(2)).GET().build();
                        var response = browser.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
                        if (response.statusCode() == 200
                                && !attrs(response.body(), "data-source-id").isEmpty()) {
                            return;
                        }
                    } catch (IOException ignored) {
                        // Catalog initialization can briefly lag behind the startup line.
                    }
                }
                TimeUnit.MILLISECONDS.sleep(350);
            }
            if (!process.isAlive()) output.join(Duration.ofSeconds(5));
            String state = process.isAlive() ? "timeout" : "exit " + process.exitValue();
            throw new AssertionError("JAR or catalog did not become ready (" + state + "): " + startupError);
        }

        private HttpRequest.Builder request(String path, Duration timeout) {
            if (!path.startsWith("/") || path.startsWith("//")) {
                throw new IllegalArgumentException("Expected local path: " + path);
            }
            return HttpRequest.newBuilder(base.resolve(path)).timeout(timeout);
        }

        private String get(String path) throws Exception {
            var response = browser.send(request(path, Duration.ofSeconds(25)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(UTF_8));
            assertEquals(200, response.statusCode(), path);
            return response.body();
        }

        private String post(String path, Map<String, String> form) throws Exception {
            var response = postResponse(path, form);
            assertEquals(200, response.statusCode(), path);
            return response.body();
        }

        private HttpResponse<String> postResponse(String path, Map<String, String> form) throws Exception {
            Document page = Jsoup.parse(get("/sources"));
            var token = page.selectFirst("input[name=_csrf]");
            assertNotNull(token, "CSRF form token");
            var payload = new LinkedHashMap<>(form);
            payload.put("_csrf", token.attr("value"));
            String body = payload.entrySet().stream().map(entry -> URLEncoder.encode(entry.getKey(), UTF_8)
                    + "=" + URLEncoder.encode(entry.getValue(), UTF_8)).collect(Collectors.joining("&"));
            return browser.send(request(path, Duration.ofSeconds(30))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body, UTF_8)).build(),
                    HttpResponse.BodyHandlers.ofString(UTF_8));
        }

        @Override public void close() throws InterruptedException {
            try {
                process.destroy();
                if (!process.waitFor(10, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    assertTrue(process.waitFor(10, TimeUnit.SECONDS), "Packaged JVM did not stop");
                }
            } finally {
                output.join(Duration.ofSeconds(5));
            }
        }
    }
}
