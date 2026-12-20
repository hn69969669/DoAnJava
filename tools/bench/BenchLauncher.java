import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.CookieManager;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.zip.ZipFile;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/** Developer-only Java 21 tool. All JVM data, cookies and network fixtures are disposable. */
class BenchLauncher {
    private static final String DEFAULT_JAR = "target/goc-tin-0.1.0-SNAPSHOT.jar";
    private static final String DB_FILE = "normal.mv.db";
    private static final String STORE_PASS = "fixture-only";
    private static final int PAGE_SIZE = 20;
    private static final int COMPARE_ROWS = 15_000;
    private static final Pattern PORT = Pattern.compile("Tomcat started on port (\\d+)");
    private static final Pattern INPUT = Pattern.compile("<input\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOKEN = Pattern.compile("^[A-Za-z0-9_\\-]+$");

    public static void main(String[] argv) throws Exception {
        final Options options;
        try {
            options = Options.parse(argv);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.println("""
                java tools/bench/BenchLauncher.java latency --output FILE [--jar JAR] [--rows 1000 5000 15000] [--repetitions 5]
                java tools/bench/BenchLauncher.java compare --before JAR --output FILE [--after JAR] [--mixed] [--repeat-rare]
                """);
            System.exit(2);
            return;
        }
        if (Runtime.version().feature() != 21) {
            throw new IllegalStateException("Run this tool with JDK 21");
        }
        // Both modes use an exclusive report file and never overwrite a result.
        if (Files.exists(options.output())) throw new IOException("Choose a new output file");
        Path work = Files.createTempDirectory("goctin-java-bench-");
        try {
            Map<String, Object> result = options.mode().equals("latency")
                ? latency(options, work) : compare(options, work);
            Files.writeString(options.output(), json(result) + "\n", StandardOpenOption.CREATE_NEW);
            System.out.println("Report: " + options.output().getFileName());
        } finally {
            removeScratch(work);
        }
    }

    private static Map<String, Object> latency(Options o, Path work) throws Exception {
        stageJar(o.after(), work, true);
        try (var stub = RssStub.start(work)) {
            var catalog = catalog("https://127.0.0.1:" + stub.port(), "RSS fixture");
            var sync = syncBenchmark(work, catalog, stub, o.repetitions());
            var feed = feedBenchmark(work, catalog, o.rows(), o.repetitions());
            return map("timestamp_utc", Instant.now().toString(), "format", "java21-bench-v1",
                "jar_sha256", sha(work.resolve("app.jar")), "repetitions", o.repetitions(), "rss", sync, "feed", feed);
        }
    }

    private static Map<String, Object> syncBenchmark(Path work, String catalog, RssStub stub, int repetitions)
            throws Exception {
        Map<String, Object> results = new LinkedHashMap<>();
        try (var app = App.start(work, catalog, stub.store())) {
            follow(app, ids(app.get("/sources"), "data-source-id"), true);
            require(app.post("/sources/sync", Map.of()).contains("4 nguồn, 0 nguồn lỗi"), "RSS warm-up failed");
            List<Scenario> scenarios = List.of(new Scenario("fast", 0, 0, 0, 0),
                new Scenario("250ms_each", 250, 250, 250, 250),
                new Scenario("one_slow", 2000, 0, 0, 0),
                new Scenario("one_timeout", 13000, 0, 0, 0));
            for (Scenario scenario : scenarios) {
                stub.delays(scenario.delays());
                List<Double> samples = new ArrayList<>();
                boolean timeout = scenario.label().equals("one_timeout");
                for (int i = 0; i < (timeout ? 1 : repetitions); i++) {
                    String csrf = csrf(app.get("/sources"));
                    stub.reset();
                    var elapsed = measure(() -> app.postWithToken("/sources/sync", Map.of(), csrf, 30));
                    require(elapsed.body().contains(timeout ? "3 nguồn, 1 nguồn lỗi" : "4 nguồn, 0 nguồn lỗi"),
                        "Unexpected RSS result for " + scenario.label());
                    stub.checkOrder();
                    if (timeout) {
                        require(elapsed.body().contains("Hết thời gian tải RSS"), "Expected timed out source");
                        String sid = ids(elapsed.body(), "data-source-id").getFirst();
                        require(ids(app.get("/?source=" + sid), "data-item-id").size() == PAGE_SIZE,
                            "Timed-out source lost previous articles");
                    }
                    samples.add(elapsed.millis());
                }
                results.put(scenario.label(), summary(samples));
                System.out.println("RSS " + scenario.label());
            }
            stub.delays(new int[] {2000, 0, 0, 0});
            String token = csrf(app.get("/sources"));
            var concurrent = stub.reset();
            try (var client = Executors.newSingleThreadExecutor()) {
                var sync = client.submit(() -> measure(() -> app.postWithToken("/sources/sync", Map.of(), token, 30)));
                require(concurrent.await(5, TimeUnit.SECONDS), "Slow sync did not start");
                var page = measure(() -> app.get("/"));
                require(!sync.isDone() && ids(page.body(), "data-item-id").size() == PAGE_SIZE,
                    "Feed did not return while sync was waiting");
                var finished = sync.get(40, TimeUnit.SECONDS);
                require(finished.body().contains("4 nguồn, 0 nguồn lỗi"), "Concurrent sync failed");
                results.put("concurrent_read", map("feed_ms", page.millis(), "sync_ms", finished.millis()));
            }
            var background = stub.reset();
            long started = System.nanoTime();
            var queued = measure(() -> app.postWithToken("/sources/sync", Map.of("background", "true"), token, 30));
            require(background.await(5, TimeUnit.SECONDS) && queued.body().contains("data-sync-running=\"true\""),
                "Expected pending RSS job");
            require(app.post("/sources/sync", Map.of("background", "true")).contains("Đang có lượt đồng bộ"),
                "Duplicate background sync accepted");
            String page;
            do {
                page = app.get("/sources");
                if (page.contains("data-sync-running=\"false\"")) break;
                Thread.sleep(100);
            } while (System.nanoTime() - started < Duration.ofSeconds(15).toNanos());
            require(page.contains("data-sync-running=\"false\"") && page.contains("4 nguồn, 0 nguồn lỗi"),
                "Background RSS did not finish successfully");
            stub.checkOrder();
            results.put("background", map("response_ms", queued.millis(), "observed_done_ms", millisSince(started)));
        }
        return results;
    }

    private static Map<String, Object> feedBenchmark(Path work, String catalog, List<Integer> counts, int repetitions)
            throws Exception {
        Map<String, Object> results = new LinkedHashMap<>();
        int previous = 0;
        for (int count : counts) {
            seed(work, previous, count, false);
            previous = count;
            try (var app = App.start(work, catalog, null)) {
                String sid = ids(app.get("/sources"), "data-source-id").getFirst();
                var cases = new ArrayList<>(List.of(new FeedCase("no_filter", "", 0, PAGE_SIZE),
                    new FeedCase("common", "bài", 0, PAGE_SIZE),
                    new FeedCase("rare", "thiên thể", 0, Math.min(PAGE_SIZE, count / 500)),
                    new FeedCase("no_match", "không xuất hiện", 0, 0)));
                if (count / 500 > PAGE_SIZE) cases.add(new FeedCase("rare_page_2", "thiên thể", 1,
                    Math.min(PAGE_SIZE, count / 500 - PAGE_SIZE)));
                Map<String, Object> report = new LinkedHashMap<>();
                for (FeedCase c : cases) {
                    filters(app, c.rule());
                    List<Double> samples = new ArrayList<>();
                    for (int i = 0; i <= repetitions; i++) {
                        var page = measure(() -> app.get("/?source=" + sid + "&page=" + c.page(), 120));
                        require(ids(page.body(), "data-item-id").size() == c.count(), "Wrong count for " + c.name());
                        if (i > 0) samples.add(page.millis());
                    }
                    var stat = summary(samples);
                    stat.put("cards", c.count());
                    report.put(c.name(), stat);
                }
                results.put(Integer.toString(count), report);
            }
        }
        return results;
    }

    private static Map<String, Object> compare(Options o, Path base) throws Exception {
        stageJar(o.before(), base, true);
        var catalog = catalog("https://example.invalid", "Fixture");
        List<String> sources;
        try (var a = App.start(base, catalog, null)) {
            sources = ids(a.get("/sources"), "data-source-id");
            require(sources.size() == 4, "Expected four comparison sources");
            follow(a, o.mixed() ? sources : sources.subList(0, 1), true);
        }
        seed(base, 0, COMPARE_ROWS, o.mixed());
        Path before = Files.createDirectory(base.resolve("before"));
        Path after = Files.createDirectory(base.resolve("after"));
        stageJar(o.before(), before, false);
        stageJar(o.after(), after, false);
        for (Path p : List.of(before, after)) Files.copy(base.resolve(DB_FILE), p.resolve(DB_FILE));
        var data = map("format", "java21-bench-v1", "sha256", map("before", sha(before.resolve("app.jar")),
            "after", sha(after.resolve("app.jar"))), "mixed", o.mixed());
        Map<String, Object> verifiedIds = new LinkedHashMap<>();
        data.put("verified_ids", verifiedIds);
        try (var a = App.start(before, catalog, null); var b = App.start(after, catalog, null)) {
            List<NamedApp> clients = o.repeatRare()
                ? List.of(new NamedApp("after", b), new NamedApp("before", a))
                : List.of(new NamedApp("before", a), new NamedApp("after", b));
            boolean subset = false;
            for (FeedCase c : compareCases(o)) {
                if (c.name().equals("subset")) {
                    subset = true;
                    for (NamedApp n : clients) follow(n.app(), sources.subList(2, 4), false);
                }
                for (NamedApp n : clients) filters(n.app(), c.rule());
                var plan = comparePlan(c, sources.getFirst(), o.mixed(), subset);
                verifiedIds.put(c.name(), plan.expected());
                Map<String, List<Double>> samples = new LinkedHashMap<>();
                clients.forEach(n -> samples.put(n.name(), new ArrayList<>()));
                for (int trial = 0; trial < 23; trial++) {
                    for (NamedApp n : trial % 2 == 0 ? clients : clients.reversed()) {
                        var measured = measure(() -> n.app().get(plan.path(), 90));
                        require(ids(measured.body(), "data-item-id").equals(plan.expected()),
                            "Wrong card order for " + n.name() + "/" + c.name());
                        if (trial >= 3) samples.get(n.name()).add(measured.millis());
                    }
                }
                Map<String, Object> stats = new LinkedHashMap<>();
                samples.forEach((name, value) -> stats.put(name, summary(value)));
                data.put(c.name(), stats);
                System.out.println("Compare " + c.name() + ": exact IDs verified");
            }
            Map<String, Object> sessions = new LinkedHashMap<>();
            for (NamedApp n : clients) {
                var app = n.app();
                filters(app, "");
                List<Double> times = new ArrayList<>();
                for (int trial = 0; trial < 23; trial++) {
                    String csrf = csrf(app.get("/sources"));
                    var measured = measure(() -> app.postWithToken("/sessions", Map.of("size", "5"), csrf, 90));
                    var sid = ids(measured.body(), "data-session-id");
                    require(sid.size() == 1 && ids(measured.body(), "data-current-id").equals(List.of("1015000")),
                        "Session order did not start with newest article");
                    app.post("/sessions/" + sid.getFirst() + "/end", Map.of());
                    if (trial >= 3) times.add(measured.millis());
                }
                sessions.put(n.name(), summary(times));
            }
            data.put("session", sessions);
        }
        return data;
    }

    static List<FeedCase> compareCases(Options o) {
        if (o.repeatRare()) return List.of(new FeedCase("rare", "thiên thể", 0, 0));
        var cases = new ArrayList<>(List.of(new FeedCase("no_filter", "", 0, 0),
            new FeedCase("common", "bài", 0, 0), new FeedCase("rare", "thiên thể", 0, 0),
            new FeedCase("rare_second", "thiên thể", 1, 0)));
        if (o.mixed()) cases.addAll(List.of(new FeedCase("fold", "", 0, 0),
            new FeedCase("archive", "", 0, 0), new FeedCase("single", "", 0, 0),
            new FeedCase("deep", "", 500, 0), new FeedCase("common_deep", "bài", 500, 0),
            new FeedCase("subset", "", 0, 0), new FeedCase("subset_rare", "thiên thể", 0, 0),
            new FeedCase("no_match", "từ không tồn tại", 0, 0)));
        return List.copyOf(cases);
    }

    static FeedPlan comparePlan(FeedCase c, String sid, boolean mixed, boolean subset) {
        int step = c.rule().equals("thiên thể") ? 500 : 1;
        String path = (mixed ? "/?page=" : "/?source=" + sid + "&page=") + c.page();
        if (Set.of("fold", "archive").contains(c.name())) {
            return new FeedPlan((c.name().equals("archive") ? "/archive" : "/") + "?q=thien+the",
                indices(500).limit(PAGE_SIZE).mapToObj(BenchLauncher::itemId).toList());
        }
        if (c.name().equals("single")) {
            return new FeedPlan("/?source=" + sid, indices(1).filter(i -> i % 4 == 0 || i % 5 == 0 && (i + 1) % 4 == 0)
                .limit(PAGE_SIZE).mapToObj(BenchLauncher::itemId).toList());
        }
        return new FeedPlan(path, c.name().equals("no_match") ? List.of() : indices(step)
            .filter(i -> !subset || i % 4 < 2 || i % 5 == 0 && (i + 1) % 4 < 2)
            .skip((long) PAGE_SIZE * c.page()).limit(PAGE_SIZE).mapToObj(BenchLauncher::itemId).toList());
    }

    private static IntStream indices(int step) {
        return IntStream.iterate(COMPARE_ROWS, i -> i > 0, i -> i - step);
    }

    private static String itemId(int index) {
        return Integer.toString(1_000_000 + index);
    }

    private static void filters(App app, String include) throws Exception {
        app.post("/filters", Map.of("include", include, "exclude", "", "scope", "BOTH"));
    }

    private static void follow(App app, List<String> sources, boolean enabled) throws Exception {
        for (String source : sources) app.post("/sources/" + source + "/follow", Map.of("following", Boolean.toString(enabled)));
    }

    private static void seed(Path work, int previous, int count, boolean mixed) throws Exception {
        require(Files.isRegularFile(work.resolve(DB_FILE)), "Fixture DB is missing; refusing another target");
        String sql = """
            INSERT INTO content_item(id,platform,item_type,identity_key,publisher,title,excerpt,original_url,first_seen,updated_at,available)
            SELECT 1000000+x, 'NEWS','ARTICLE','bench-'||x,'Fixture',
              CASE WHEN MOD(x,500)=0 THEN 'Bài thiên thể ' ELSE 'Bài phổ biến ' END || x,
              'Trích đoạn giả lập dùng để đo toàn bộ đường đi của bộ lọc Java.',
              'https://example.invalid/bench/'||x,
              DATEADD('SECOND', x, TIMESTAMP '2026-01-01 00:00:00'),
              TIMESTAMP '2026-01-01 00:00:00', TRUE
            FROM SYSTEM_RANGE(%d,%d);
            """.formatted(previous + 1, count);
        String rows = mixed ? """
            INSERT INTO item_source(item_id,source_id)
            SELECT c.id,s.id FROM content_item c CROSS JOIN source_target s
            WHERE c.id BETWEEN %d AND %d
              AND (s.catalog_key=CONCAT('bench-',MOD(c.id,4))
                   OR (MOD(c.id,5)=0 AND s.catalog_key=CONCAT('bench-',MOD(c.id+1,4))));
            """ : """
            INSERT INTO item_source(item_id,source_id)
            SELECT id,(SELECT id FROM source_target WHERE catalog_key='bench-0') FROM content_item
            WHERE id BETWEEN %d AND %d;
            """;
        Files.writeString(work.resolve("seed.sql"), sql + rows.formatted(1_000_001 + previous, 1_000_000 + count));
        runTool(work, "seed.log", java("java"), "-Xms16m", "-Xmx256m", "-XX:+UseSerialGC", "-cp", "h2.jar", "org.h2.tools.RunScript",
            "-url", "jdbc:h2:file:./normal;IFEXISTS=TRUE", "-user", "sa", "-password", "",
            "-script", "seed.sql", "-options", "CHARSET", "'UTF-8'");
    }

    private static void stageJar(Path jar, Path work, boolean needsH2) throws Exception {
        Files.copy(jar, work.resolve("app.jar"));
        if (needsH2) try (var archive = new ZipFile(work.resolve("app.jar").toFile())) {
            var h2 = archive.stream().filter(e -> e.getName().matches("BOOT-INF/lib/h2-[^/]+\\.jar")).toList();
            require(h2.size() == 1, "Expected exactly one bundled H2 JAR");
            try (var in = archive.getInputStream(h2.getFirst())) { Files.copy(in, work.resolve("h2.jar")); }
        }
    }

    private static String catalog(String host, String publisher) {
        return json(map("app", map("catalog", map("rss", IntStream.range(0, 4).mapToObj(i ->
            map("key", "bench-" + i, "publisher", publisher, "label", "Nguồn " + (i + 1),
                "url", host + "/" + i)).toList()))));
    }

    private static String java(String tool) {
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        return Path.of(System.getProperty("java.home"), "bin", tool + (windows ? ".exe" : "")).toString();
    }

    private static ProcessBuilder process(Path work, Path log, List<String> command) throws IOException {
        // Explicit environment allowlist: no inherited provider settings, keys, proxies or JVM flags.
        var builder = new ProcessBuilder(command).directory(work.toFile()).redirectErrorStream(true)
            .redirectOutput(log.toFile());
        var environment = builder.environment();
        var original = new LinkedHashMap<>(environment);
        environment.clear();
        for (String name : List.of("SystemRoot", "WINDIR", "SystemDrive")) {
            original.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name)).findFirst()
                .ifPresent(e -> environment.put(e.getKey(), e.getValue()));
        }
        Path home = Files.createDirectories(work.resolve("home"));
        for (String name : List.of("HOME", "USERPROFILE", "LOCALAPPDATA", "APPDATA", "TEMP", "TMP", "TMPDIR"))
            environment.put(name, home.toString());
        return builder;
    }

    private static void runTool(Path work, String log, String... args) throws Exception {
        Process child = process(work, work.resolve(log), List.of(args)).start();
        try {
            if (!child.waitFor(60, TimeUnit.SECONDS)) throw new IOException(log + " timed out");
            if (child.exitValue() != 0) {
                String error = new String(Files.readAllBytes(work.resolve(log)), StandardCharsets.UTF_8).lines()
                    .filter(l -> l.contains("Exception") || l.contains("not supported")).findFirst().orElse("");
                throw new IOException(log + " failed (exit " + child.exitValue() + "): " + error);
            }
        } finally {
            stop(child);
        }
    }

    private static void stop(Process p) throws InterruptedException {
        if (!p.isAlive()) return;
        p.destroy();
        if (!p.waitFor(8, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            if (!p.waitFor(8, TimeUnit.SECONDS)) throw new IllegalStateException("Could not stop isolated process");
        }
    }

    private static void removeScratch(Path root) throws IOException {
        // Root comes only from createTempDirectory; do not follow symlinks.
        try (var paths = Files.walk(root)) {
            for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        }
    }

    private static final class App implements AutoCloseable {
        private final Process child;
        private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .proxy(ProxySelector.of(null)).cookieHandler(new CookieManager()).connectTimeout(Duration.ofSeconds(3)).build();
        private int port;

        static App start(Path work, String catalog, Path trust) throws Exception {
            var args = new ArrayList<>(List.of(java("java"), "-Dfile.encoding=UTF-8",
                "-Duser.home=" + work.resolve("home"), "-Djava.io.tmpdir=" + work.resolve("home"),
                "-XX:ActiveProcessorCount=2", "-Xms48m", "-Xmx512m", "-XX:+UseSerialGC"));
            if (trust != null) {
                args.add("-Djavax.net.ssl.trustStore=" + trust);
                args.add("-Djavax.net.ssl.trustStorePassword=" + STORE_PASS);
            }
            args.addAll(List.of("-jar", "app.jar", "--spring.profiles.active=default", "--server.address=127.0.0.1",
                "--server.port=0", "--spring.datasource.url=jdbc:h2:file:./normal;WRITE_DELAY=0",
                "--spring.datasource.username=sa", "--spring.datasource.password=", "--app.sync.scheduled-enabled=false",
                "--GOCTIN_YOUTUBE_SYNC_ENABLED=false", "--app.youtube.public-sync-enabled=false",
                "--app.youtube.api-key-file=./unused-key", "--app.open-browser=false", "--app.translation.enabled=false"));
            Path log = work.resolve("app.log");
            var builder = process(work, log, args);
            builder.environment().put("SPRING_APPLICATION_JSON", catalog);
            var app = new App(builder.start());
            try {
                long start = System.nanoTime();
                while (app.child.isAlive() && System.nanoTime() - start < Duration.ofSeconds(180).toNanos()) {
                    if (Files.exists(log)) {
                        String output = new String(Files.readAllBytes(log), StandardCharsets.UTF_8);
                        var match = PORT.matcher(output);
                        if (output.contains("Started GocTinApplication") && match.find()) {
                            app.port = Integer.parseInt(match.group(1));
                            try {
                                if (ids(app.get("/sources", 2), "data-source-id").size() == 4) return app;
                            } catch (IOException e) {
                                // Catalog population can complete after Spring reports startup.
                            }
                        }
                    }
                    Thread.sleep(350);
                }
                String failure = Files.exists(log) ? new String(Files.readAllBytes(log), StandardCharsets.UTF_8)
                    .lines().filter(l -> l.contains("ERROR") || l.startsWith("Caused by:"))
                    .limit(3).collect(java.util.stream.Collectors.joining(" | ")) : "";
                throw new IOException("JAR or fixture catalog not ready (check JDK 21 and packaged build): " + failure);
            } catch (Exception e) {
                app.close();
                throw e;
            }
        }

        private App(Process process) { child = process; }

        String get(String path) throws IOException, InterruptedException { return get(path, 12); }
        String get(String path, int seconds) throws IOException, InterruptedException {
            return receive(request(path, seconds).GET().build());
        }

        String post(String path, Map<String, String> form) throws IOException, InterruptedException {
            return postWithToken(path, form, csrf(get("/sources")), 30);
        }

        String postWithToken(String path, Map<String, String> form, String csrf, int seconds)
                throws IOException, InterruptedException {
            var fields = new LinkedHashMap<>(form);
            fields.put("_csrf", csrf);
            String body = fields.entrySet().stream()
                .map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(java.util.stream.Collectors.joining("&"));
            return receive(request(path, seconds).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
        }

        private HttpRequest.Builder request(String path, int seconds) {
            require(path.startsWith("/") && !path.startsWith("//"), "Expected fixture relative path");
            return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(seconds));
        }

        private String receive(HttpRequest request) throws IOException, InterruptedException {
            for (int redirect = 0; redirect < 6; redirect++) {
                var result = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (result.statusCode() == 200) return result.body();
                if (!Set.of(301, 302, 303).contains(result.statusCode()))
                    throw new IOException("Local fixture HTTP " + result.statusCode() + " on " + request.uri().getPath());
                URI next = request.uri().resolve(result.headers().firstValue("Location").orElseThrow(
                    () -> new IOException("Local fixture returned a redirect without Location")));
                require(isLocalRedirect(next, port), "Non-loopback fixture redirect rejected");
                request = HttpRequest.newBuilder(next).timeout(request.timeout().orElseThrow()).GET().build();
            }
            throw new IOException("Too many local fixture redirects");
        }

        @Override public void close() throws Exception {
            try { stop(child); } finally { client.close(); }
        }
    }

    private static final class RssStub implements AutoCloseable {
        private final HttpsServer server;
        private final ExecutorService executor = Executors.newFixedThreadPool(8);
        private final List<Integer> order = Collections.synchronizedList(new ArrayList<>());
        private final Path store;
        private volatile int[] millisecond = {0, 0, 0, 0};
        private volatile CountDownLatch request = new CountDownLatch(1);

        static RssStub start(Path work) throws Exception {
            Path store = work.resolve("fixture.p12");
            runTool(work, "keytool.log", java("keytool"), "-J-Xms16m", "-J-Xmx128m", "-J-XX:+UseSerialGC", "-genkeypair", "-alias", "fixture",
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "1", "-storetype", "PKCS12",
                "-keystore", store.toString(), "-storepass", STORE_PASS, "-dname", "CN=localhost",
                "-ext", "SAN=ip:127.0.0.1", "-noprompt");
            KeyStore ks = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(store)) { ks.load(in, STORE_PASS.toCharArray()); }
            var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keys.init(ks, STORE_PASS.toCharArray());
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(keys.getKeyManagers(), null, null);
            return new RssStub(store, ctx);
        }

        private RssStub(Path store, SSLContext ssl) throws IOException {
            this.store = store;
            server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setHttpsConfigurator(new HttpsConfigurator(ssl));
            server.setExecutor(executor);
            server.createContext("/", exchange -> {
                try (exchange) {
                    String path = exchange.getRequestURI().getPath();
                    if (!path.matches("/[0-3]") || !exchange.getRequestMethod().equals("GET")) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    int index = Integer.parseInt(path.substring(1));
                    order.add(index);
                    request.countDown();
                    Thread.sleep(millisecond[index]);
                    byte[] bytes = rss(index).getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/rss+xml; charset=UTF-8");
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                } catch (IOException e) {
                    // Timeout intentionally closes one socket before its body is sent.
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            server.start();
        }

        private static String rss(int index) {
            var xml = new StringBuilder("<rss version='2.0'><channel><title>Fixture</title>"
                + "<link>https://example.invalid/</link><description>Fixture</description>");
            for (int i = 0; i < 40; i++) {
                String id = index + "-" + i;
                xml.append("<item><title>Fixture ").append(id).append("</title><link>https://example.invalid/articles/")
                    .append(index).append('/').append(i).append("</link><guid isPermaLink='false'>")
                    .append(id).append("</guid></item>");
            }
            return xml.append("</channel></rss>").toString();
        }

        Path store() { return store; }
        int port() { return server.getAddress().getPort(); }
        void delays(int[] times) { millisecond = times.clone(); }

        CountDownLatch reset() {
            order.clear();
            return request = new CountDownLatch(1);
        }

        void checkOrder() {
            require(List.copyOf(order).equals(List.of(0, 1, 2, 3)), "Unexpected RSS request order");
        }

        @Override public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    static boolean isLocalRedirect(URI next, int port) {
        return "http".equals(next.getScheme()) && "127.0.0.1".equals(next.getHost())
            && next.getPort() == port && next.getRawUserInfo() == null;
    }

    static List<String> ids(String html, String attribute) {
        var m = attr(attribute).matcher(html);
        List<String> values = new ArrayList<>();
        while (m.find()) {
            String value = m.group(1);
            require(value.matches("[0-9]+|[A-Z]+"), "Unexpected value for " + attribute);
            values.add(value);
        }
        return values;
    }

    static String csrf(String html) {
        var input = INPUT.matcher(html);
        while (input.find()) {
            var name = attr("name").matcher(input.group());
            var value = attr("value").matcher(input.group());
            if (name.find() && name.group(1).equals("_csrf") && value.find() && TOKEN.matcher(value.group(1)).matches())
                return value.group(1);
        }
        throw new IllegalStateException("No valid CSRF field on fixture");
    }

    private static Pattern attr(String name) {
        return Pattern.compile("\\s" + Pattern.quote(name) + "\\s*=\\s*\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    }

    private static Timed measure(Callable<String> work) throws Exception {
        long start = System.nanoTime();
        String response = work.call();
        return new Timed(millisSince(start), response);
    }

    private static double millisSince(long start) {
        return Math.round((System.nanoTime() - start) / 100_000.0) / 10.0;
    }

    static Map<String, Object> summary(List<Double> samples) {
        var sorted = samples.stream().sorted().toList();
        int n = sorted.size();
        require(n > 0, "Expected at least one benchmark sample");
        double median = n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2) + sorted.get(n / 2 - 1)) / 2;
        return map("p95_ms", sorted.get((95 * n - 1) / 100), "timeouts", 0, "samples_ms", samples,
            "median_ms", median, "min_ms", sorted.getFirst(), "max_ms", sorted.getLast());
    }

    private static String sha(Path jar) throws Exception {
        var md = MessageDigest.getInstance("SHA-256");
        try (var in = Files.newInputStream(jar)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) != -1;) md.update(buffer, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    private static void require(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }

    private static String encode(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static Map<String, Object> map(Object... items) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < items.length; i += 2) map.put((String) items[i], items[i + 1]);
        return map;
    }

    static String json(Object value) {
        if (value instanceof Map<?, ?> map) return map.entrySet().stream()
            .map(e -> json(e.getKey()) + ":" + json(e.getValue())).collect(java.util.stream.Collectors.joining(",", "{", "}"));
        if (value instanceof List<?> list) return list.stream().map(BenchLauncher::json)
            .collect(java.util.stream.Collectors.joining(",", "[", "]"));
        if (value instanceof Number || value instanceof Boolean) return value.toString();
        if (value instanceof String s) {
            var escaped = new StringBuilder("\"");
            s.codePoints().forEach(c -> {
                switch (c) {
                    case '\"' -> escaped.append("\\\"");
                    case '\\' -> escaped.append("\\\\");
                    default -> {
                        if (c < 32) escaped.append("\\u%04x".formatted(c));
                        else escaped.appendCodePoint(c);
                    }
                }
            });
            return escaped.append('"').toString();
        }
        throw new IllegalArgumentException("Unsupported JSON data");
    }

    record Scenario(String label, int... delays) {}
    record FeedCase(String name, String rule, int page, int count) {}
    record FeedPlan(String path, List<String> expected) {}
    record Timed(double millis, String body) {}
    record NamedApp(String name, App app) {}

    record Options(String mode, Path before, Path after, Path output, List<Integer> rows,
                   int repetitions, boolean mixed, boolean repeatRare) {
        static Options parse(String[] argv) {
            if (argv.length == 0 || !Set.of("latency", "compare").contains(argv[0]))
                throw new IllegalArgumentException("Choose latency or compare");
            boolean latency = argv[0].equals("latency");
            Path before = null, after = Path.of(DEFAULT_JAR), output = null;
            List<Integer> rows = List.of(1000, 5000, 15000);
            int repetitions = 5;
            boolean mixed = false, repeatRare = false;
            var used = new HashSet<String>();
            for (int i = 1; i < argv.length; i++) {
                String flag = argv[i];
                if (!used.add(flag)) throw new IllegalArgumentException("Repeated option: " + flag);
                switch (flag) {
                    case "--mixed" -> { if (latency) throw invalid(flag); mixed = true; }
                    case "--repeat-rare" -> { if (latency) throw invalid(flag); repeatRare = true; }
                    case "--rows" -> {
                        if (!latency) throw invalid(flag);
                        List<Integer> parsed = new ArrayList<>();
                        while (i + 1 < argv.length && !argv[i + 1].startsWith("--")) parsed.add(Integer.parseInt(argv[++i]));
                        if (parsed.isEmpty() || parsed.getFirst() < 500 || !parsed.equals(parsed.stream().distinct().sorted().toList()))
                            throw new IllegalArgumentException("Fixture counts must be increasing and at least 500");
                        rows = List.copyOf(parsed);
                    }
                    default -> {
                        if (i + 1 >= argv.length || argv[i + 1].startsWith("--")) throw invalid(flag);
                        String val = argv[++i];
                        switch (flag) {
                            case "--before" -> { if (latency) throw invalid(flag); before = Path.of(val); }
                            case "--after" -> { if (latency) throw invalid(flag); after = Path.of(val); }
                            case "--jar" -> { if (!latency) throw invalid(flag); after = Path.of(val); }
                            case "--output" -> output = Path.of(val);
                            case "--repetitions" -> {
                                if (!latency) throw invalid(flag);
                                repetitions = Integer.parseInt(val);
                                if (repetitions < 2) throw new IllegalArgumentException("Choose at least two repetitions");
                            }
                            default -> throw invalid(flag);
                        }
                    }
                }
            }
            if (output == null || !latency && before == null) throw new IllegalArgumentException("Required path is missing");
            return new Options(argv[0], before, after, output, rows, repetitions, mixed, repeatRare);
        }

        private static IllegalArgumentException invalid(String flag) {
            return new IllegalArgumentException("Invalid or missing value for " + flag);
        }
    }
}
