package vn.goctin.video.youtube;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/** Windows CurrentUser DPAPI; same wire format as the previous local helper. */
final class WindowsOAuthVault implements OAuthVault {
    private static final int MAX_BYTES = 32 * 1024;
    private static final Duration PROCESS_TIMEOUT = Duration.ofSeconds(30);
    private final Path directory;
    private final Path current;
    private final Path legacy;

    WindowsOAuthVault(Path directory) {
        this.directory = directory;
        current = directory.resolve("youtube-goctin.dpapi");
        legacy = directory.resolve("youtube-ca-nhan.dpapi");
    }

    @Override public String version() throws IOException {
        if (Files.notExists(current, NOFOLLOW_LINKS)) return "";
        if (!safeDirectory()) throw unavailable();
        var attrs = Files.readAttributes(current, java.nio.file.attribute.BasicFileAttributes.class, NOFOLLOW_LINKS);
        if (!attrs.isRegularFile()) throw unavailable();
        return attrs.fileKey() + "/" + attrs.lastModifiedTime() + "/" + attrs.size();
    }

    public boolean persistent() { return true; }

    private boolean safeDirectory() {
        return Files.isDirectory(directory.getParent(), NOFOLLOW_LINKS)
            && Files.isDirectory(directory, NOFOLLOW_LINKS);
    }

    public boolean legacyAvailable() {
        return safeDirectory() && Files.isRegularFile(legacy, NOFOLLOW_LINKS);
    }

    public byte[] loadLegacy() throws IOException { return read(legacy); }
    public byte[] load() throws IOException { return read(current); }

    private byte[] read(Path path) throws IOException {
        if (Files.notExists(path, NOFOLLOW_LINKS)) return null;
        if (!safeDirectory() || !Files.isRegularFile(path, NOFOLLOW_LINKS)) throw unavailable();
        try (var stream = Files.newInputStream(path, NOFOLLOW_LINKS)) {
            return dpapi(stream.readNBytes(MAX_BYTES + 1), true);
        }
    }

    public void save(byte[] value) throws IOException {
        Path parent = directory.getParent();
        if (Files.notExists(parent, NOFOLLOW_LINKS)) Files.createDirectory(parent);
        if (!Files.isDirectory(parent, NOFOLLOW_LINKS)) throw unavailable();
        if (Files.notExists(directory, NOFOLLOW_LINKS)) Files.createDirectory(directory);
        if (!safeDirectory() || (Files.exists(current, NOFOLLOW_LINKS)
                && !Files.isRegularFile(current, NOFOLLOW_LINKS))) throw unavailable();
        byte[] encrypted = dpapi(value, false);
        Path staging = Files.createTempFile(directory, ".youtube-", ".tmp");
        try {
            Files.write(staging, encrypted, NOFOLLOW_LINKS, java.nio.file.StandardOpenOption.WRITE);
            Files.move(staging, current, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    public void clear() throws IOException {
        if (Files.notExists(current, NOFOLLOW_LINKS)) return;
        if (!safeDirectory() || !Files.isRegularFile(current, NOFOLLOW_LINKS)) throw unavailable();
        Files.deleteIfExists(current);
    }

    // Built-in Windows PowerShell bridges .NET DPAPI without installing Python or native libraries.
    // The command is static. Neither arguments, environment, script nor temporary files carry plaintext.
    private static byte[] dpapi(byte[] bytes, boolean decrypt) throws IOException {
        if (bytes.length == 0 || bytes.length > MAX_BYTES) throw unavailable();
        String script = """
                $ErrorActionPreference='Stop';
                Add-Type -AssemblyName System.Security;
                $buffer=[IO.MemoryStream]::new();
                [Console]::OpenStandardInput().CopyTo($buffer);
                $data=[Security.Cryptography.ProtectedData]::%s($buffer.ToArray(),$null,[Security.Cryptography.DataProtectionScope]::CurrentUser);
                [Console]::OpenStandardOutput().Write($data,0,$data.Length);
                """.formatted(decrypt ? "Unprotect" : "Protect").replace('\n', ' ');
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot == null || systemRoot.isBlank()) throw unavailable();
        Path shell = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        if (!shell.isAbsolute() || !Files.isRegularFile(shell, NOFOLLOW_LINKS)) throw unavailable();
        var builder = new ProcessBuilder(shell.toString(), "-NoProfile", "-NonInteractive", "-NoLogo",
                "-Command", script).redirectError(ProcessBuilder.Redirect.DISCARD);
        var keep = Set.of("SYSTEMROOT", "WINDIR", "TEMP", "TMP", "USERPROFILE", "LOCALAPPDATA", "APPDATA");
        builder.environment().keySet().removeIf(name -> !keep.contains(name.toUpperCase(java.util.Locale.ROOT)));
        return exchange(builder.start(), bytes, PROCESS_TIMEOUT);
    }

    static byte[] exchange(Process process, byte[] bytes, Duration timeout) throws IOException {
        // Bound startup, pipe I/O and process exit together. Slow first launches on Windows CI
        // get a reasonable allowance, but a stalled subprocess still fails closed.
        FutureTask<byte[]> exchange = new FutureTask<>(() -> {
            try (var output = process.getOutputStream()) { output.write(bytes); }
            try (var input = process.getInputStream()) {
                byte[] result = input.readNBytes(MAX_BYTES + 1);
                if (result.length == 0 || result.length > MAX_BYTES || process.waitFor() != 0) throw unavailable();
                return result;
            }
        });
        try {
            Thread.ofVirtual().name("goctin-windows-dpapi").start(exchange);
            return exchange.get(timeout.toNanos(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException | ExecutionException failed) {
            throw unavailable();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            exchange.cancel(true);
        }
    }

    private static IOException unavailable() { return new IOException("Không mở được kho YouTube trên Windows."); }
}
