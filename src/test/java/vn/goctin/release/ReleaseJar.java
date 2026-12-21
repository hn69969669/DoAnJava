package vn.goctin.release;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Packaged-application checks without access to a personal library, cookies or provider configuration. */
final class ReleaseJar implements AutoCloseable {
    private static final Duration REQUEST = Duration.ofSeconds(35);
    private static final Pattern PORT = Pattern.compile("Tomcat started on port (\\d+)");
    private final Child child;
    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .proxy(ProxySelector.of(null))
        .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
        .build();
    private URI origin;

    private ReleaseJar(Child child) { this.child = child; }

    static String install(Path jar, Path work) throws Exception {
        Files.createDirectories(work);
        var copied = Files.copy(jar, work.resolve("app.jar"));
        var digest = MessageDigest.getInstance("SHA-256");
        try (var input = Files.newInputStream(copied)) {
            byte[] buffer = new byte[65536];
            for (int read; (read = input.read(buffer)) != -1; ) digest.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static ReleaseJar start(Path work, boolean demo, String... config) throws Exception {
        var filename = demo ? "demo" : "normal";
        var child = launch(work,
            "--spring.profiles.active=" + (demo ? "demo" : "default"),
            "--spring.datasource.url=jdbc:h2:file:./" + filename + ";WRITE_DELAY=0",
            config);
        var app = new ReleaseJar(child);
        try {
            app.awaitReady();
            return app;
        } catch (Exception | AssertionError failure) {
            try { app.close(); } catch (InterruptedException cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    static Child launch(Path work, String... config) throws IOException {
        return launch(work, null, null, config);
    }

    private static Child launch(Path work, String profile, String datasource, String[] config)
            throws IOException {
        var home = Files.createDirectories(work.resolve("home")).toAbsolutePath();
        var temp = Files.createDirectories(work.resolve("tmp")).toAbsolutePath();
        var javaExecutable = Path.of(System.getProperty("java.home"), "bin",
            System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java");
        var command = new ArrayList<>(List.of(javaExecutable.toString(), "-Xmx512m", "-XX:ActiveProcessorCount=2", "-Duser.home=./home", "-Djava.io.tmpdir=./tmp",
            "-jar", "app.jar", "--server.port=0", "--server.address=127.0.0.1",
            "--app.open-browser=false", "--app.sync.scheduled-enabled=false", "--app.youtube.public-sync-enabled=false",
            "--GOCTIN_YOUTUBE_SYNC_ENABLED=false", "--app.translation.enabled=false",
            "--app.youtube.api-key-file=./test-api-key", "--app.data-root=./isolated"));
        if (profile != null) command.add(profile);
        if (datasource != null) command.add(datasource);
        var json = "--spring.application.json=";
        for (var option : config) if (!option.startsWith(json)) command.add(option);
        var builder = new ProcessBuilder(command).directory(work.toFile()).redirectErrorStream(true);
        var env = builder.environment();
        env.keySet().removeIf(key -> !List.of("SYSTEMROOT", "WINDIR", "PATH", "OS", "PATHEXT", "COMSPEC")
            .contains(key.toUpperCase(java.util.Locale.ROOT)));
        for (var option : config) if (option.startsWith(json)) env.put("SPRING_APPLICATION_JSON", option.substring(json.length()));
        env.put("HOME", home.toString());
        env.put("USERPROFILE", home.toString());
        env.put("APPDATA", home.toString());
        env.put("LOCALAPPDATA", home.toString());
        env.put("TEMP", temp.toString());
        env.put("TMP", temp.toString());
        return new Child(builder.start());
    }

    private void awaitReady() throws Exception {
        var deadline = System.nanoTime() + Duration.ofSeconds(120).toNanos();
        while (child.process.isAlive() && System.nanoTime() < deadline) {
            if (child.port > 0 && child.ready) {
                origin = URI.create("http://127.0.0.1:" + child.port);
                try {
                    var sources = send("/sources", null, Duration.ofSeconds(3));
                    if (sources.statusCode() == 200 && !parse(sources).select("[data-source-id]").isEmpty()) return;
                } catch (IOException notReady) { /* Catalog is not yet ready. */ }
            }
            Thread.sleep(250);
        }
        if (!child.process.isAlive()) child.drain();
        throw new IllegalStateException("JAR did not initialize its catalog ("
            + (child.process.isAlive() ? "still running" : "exit " + child.process.exitValue())
            + "): " + child.startupError);
    }

    Document get(String path) throws Exception {
        var response = send(path, null, REQUEST);
        for (int hops = 0; hops < 4 && List.of(301, 302, 303, 307, 308).contains(response.statusCode()); hops++) {
            response = send(redirectPath(response), null, REQUEST);
        }
        check(response.statusCode() == 200, "GET " + path + ": HTTP " + response.statusCode());
        return parse(response);
    }

    private String redirectPath(HttpResponse<?> response) {
        var target = response.uri().resolve(response.headers().firstValue("location").orElseThrow());
        check(sameOrigin(target), "JAR test refused redirect outside loopback.");
        return target.getRawPath() + (target.getRawQuery() == null ? "" : "?" + target.getRawQuery());
    }

    Document post(String path, Map<String, String> fields) throws Exception {
        var token = Objects.requireNonNull(get("/sources").selectFirst("input[name=_csrf]"), "CSRF form").val();
        var data = new HashMap<>(fields);
        data.put("_csrf", token);
        var response = send(path, data, REQUEST);
        if (response.statusCode() == 302 || response.statusCode() == 303) {
            return get(redirectPath(response));
        }
        check(response.statusCode() == 200, "POST " + path + ": HTTP " + response.statusCode());
        return parse(response);
    }

    int rejectedPost(String path, Map<String, String> fields) throws Exception {
        return send(path, fields, REQUEST).statusCode();
    }

    private HttpResponse<String> send(String path, Map<String, String> fields, Duration timeout) throws Exception {
        URI uri = origin.resolve(path);
        check(sameOrigin(uri), "JAR test refused request outside loopback.");
        var request = HttpRequest.newBuilder(uri).timeout(timeout);
        if (fields == null) request.GET();
        else request.header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(fields.entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&")), UTF_8));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString(UTF_8));
    }

    private boolean sameOrigin(URI uri) {
        return "http".equals(uri.getScheme()) && "127.0.0.1".equals(uri.getHost()) && origin.getPort() == uri.getPort();
    }

    private static Document parse(HttpResponse<String> response) {
        return Jsoup.parse(response.body());
    }

    private static String encode(String value) { return URLEncoder.encode(value, UTF_8); }

    static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }

    @Override
    public void close() throws InterruptedException {
        client.shutdownNow();
        child.close();
    }

    static final class Child implements AutoCloseable {
        private final Process process;
        private final Thread output;
        private volatile int port;
        private volatile boolean ready;
        private volatile boolean rejectedLibrary;
        private volatile String startupError = "no startup error details";

        private Child(Process process) {
            this.process = process;
            output = Thread.startVirtualThread(() -> {
                try (var stream = process.inputReader(UTF_8)) {
                    for (String line; (line = stream.readLine()) != null; ) {
                        var bound = PORT.matcher(line);
                        if (bound.find()) port = Integer.parseInt(bound.group(1));
                        if (line.contains("Started GocTinApplication")) ready = true;
                        if (line.contains("LocalLibrary.initialize")) rejectedLibrary = true;
                        if (line.startsWith("Caused by:") || line.startsWith("Reason:")
                                || line.startsWith("Error") || line.contains(" ERROR ")
                                || line.startsWith("# There is insufficient") || line.startsWith("Could not")) {
                            startupError = line;
                        }
                    }
                } catch (IOException closed) {
                    if (process.isAlive()) startupError = "Could not read JAR output";
                }
            });
        }

        boolean waitFor(Duration timeout) throws InterruptedException {
            return process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS) && drain();
        }

        int exitCode() { return process.exitValue(); }

        boolean rejectedLibrary() { return rejectedLibrary; }

        private boolean drain() throws InterruptedException { return output.join(Duration.ofSeconds(5)); }

        @Override
        public void close() throws InterruptedException {
            if (process.isAlive()) process.destroy();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                check(process.waitFor(20, TimeUnit.SECONDS), "JAR process did not stop.");
            }
            check(drain(), "JAR output did not close.");
        }
    }
}
