import java.net.URI;
import java.util.List;

/** Fast contracts for the standalone benchmark; no server or test dependencies. */
class BenchLauncherTest {
    public static void main(String[] args) {
        var latency = BenchLauncher.Options.parse(new String[]{"latency", "--output", "out.json", "--rows", "500", "15000"});
        check(latency.rows().equals(List.of(500, 15000)) && latency.repetitions() == 5, "latency CLI defaults");
        var compare = BenchLauncher.Options.parse(new String[]{"compare", "--before", "old.jar",
            "--output", "out.json", "--mixed"});
        check(BenchLauncher.compareCases(compare).size() == 12, "mixed mode cases");
        rejects("latency", "--output", "o.json", "--rows", "1000", "500");
        rejects("latency", "--output", "o.json", "--repetitions", "1");
        rejects("latency", "--output", "o.json", "--mixed");
        rejects("compare", "--output", "o.json");
        var rare = BenchLauncher.comparePlan(new BenchLauncher.FeedCase("rare_second", "thiên thể", 1, 0), "3", false, false);
        check(rare.path().equals("/?source=3&page=1") && rare.expected().size() == 10
            && rare.expected().getFirst().equals("1005000"), "second rare page");
        var fold = BenchLauncher.comparePlan(new BenchLauncher.FeedCase("fold", "", 0, 0), "3", true, false);
        check(fold.path().equals("/?q=thien+the") && fold.expected().getLast().equals("1005500"), "unaccented search");
        var subset = BenchLauncher.comparePlan(new BenchLauncher.FeedCase("subset", "", 0, 0), "3", true, true);
        check(subset.expected().size() == 20 && subset.expected().getFirst().equals("1015000")
            && !subset.expected().contains("1014999"), "mixed fixtures retain only followed sources");
        check(BenchLauncher.csrf("<input value=\"AA_bb-123\" name=\"_csrf\">").equals("AA_bb-123"), "CSRF attributes");
        check(BenchLauncher.ids("<article data-item-id=\"123\"></article>", "data-item-id").equals(List.of("123")), "HTML data ID");
        check(BenchLauncher.isLocalRedirect(URI.create("http://127.0.0.1:8080/sources"), 8080), "same origin redirect");
        check(!BenchLauncher.isLocalRedirect(URI.create("http://127.0.0.1:8081/sources"), 8080)
            && !BenchLauncher.isLocalRedirect(URI.create("http://user@127.0.0.1:8080/sources"), 8080)
            && !BenchLauncher.isLocalRedirect(URI.create("https://example.invalid"), 8080), "redirects cannot escape fixture");
        check(BenchLauncher.summary(List.of(9d, 2d, 4d, 7d)).get("median_ms").equals(5.5), "median");
        check(BenchLauncher.json(List.of("tiếng Việt", "quote\"\\\n")).equals("[\"tiếng Việt\",\"quote\\\"\\\\\\u000a\"]"), "report JSON encoding");
        System.out.println("PASS: CLI, fixture expectations, CSRF, redirect boundaries and JSON summary");
    }

    private static void rejects(String... argv) {
        try { BenchLauncher.Options.parse(argv); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected rejected arguments");
    }

    private static void check(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }
}
