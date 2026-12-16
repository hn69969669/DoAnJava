package goctin.source;

import goctin.InvalidInputException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/** Per-library preference; never reads or writes credentials or article data. */
@Component
final class RssRefreshSettings {
    private static final String FILE = "rss-refresh-minutes.txt";
    static final List<Integer> CHOICES = List.of(0, 5, 10, 15, 30, 60, 120);
    record Schedule(long intervalMs, long changedAt) {}

    private final boolean enabled;
    private final Path file;
    private volatile Schedule schedule;

    @Autowired
    RssRefreshSettings(Environment env) {
        this(env.acceptsProfiles(Profiles.of("!demo & !test"))
                && env.getProperty("app.sync.scheduled-enabled", Boolean.class, false),
            preference(env.getProperty("app.active-library", "")),
            env.getProperty("app.sync.interval-ms", Long.class, 1_800_000L));
    }

    RssRefreshSettings(boolean enabled, Path file, long defaultMs) {
        this.enabled = enabled;
        this.file = file;
        schedule = new Schedule(enabled ? load(Math.clamp(defaultMs, 1, 86_400_000)) : 0, System.nanoTime());
    }

    boolean enabled() { return enabled; }
    Schedule schedule() { return schedule; }

    int selectedMinutes() {
        long value = schedule.intervalMs();
        int minutes = (int) (value / 60_000);
        return value % 60_000 == 0 && CHOICES.contains(minutes) ? minutes : -1;
    }

    String label() {
        long interval = schedule.intervalMs();
        if (interval == 0) return "Tắt";
        if (interval % 60_000 == 0) return (interval / 60_000) + " phút";
        return Math.ceilDiv(interval, 1000) + " giây";
    }

    synchronized void select(int minutes) throws IOException {
        if (!enabled || !CHOICES.contains(minutes)) throw new InvalidInputException();
        Path directory = file.getParent();
        Files.createDirectories(directory);
        Path staged = Files.createTempFile(directory, "rss-refresh-", ".tmp");
        try {
            Files.writeString(staged, Integer.toString(minutes), StandardCharsets.US_ASCII);
            Files.move(staged, file, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
        schedule = new Schedule(minutes * 60_000L, System.nanoTime());
    }

    private long load(long fallback) {
        if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) return fallback;
        try (var in = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            String text = new String(in.readNBytes(5), StandardCharsets.US_ASCII);
            if (!text.matches("[0-9]{1,3}")) return fallback;
            int minutes = Integer.parseInt(text);
            return CHOICES.contains(minutes) ? minutes * 60_000L : fallback;
        } catch (IOException | SecurityException ex) {
            return fallback;
        }
    }

    private static Path preference(String library) {
        // LocalLibrary validates the library name before Spring starts.
        Path directory = Path.of("data");
        if (library.matches("[a-z0-9][a-z0-9_-]{0,31}")) {
            directory = directory.resolve("libraries").resolve("library-" + library);
        }
        return directory.resolve(FILE).toAbsolutePath().normalize();
    }
}
