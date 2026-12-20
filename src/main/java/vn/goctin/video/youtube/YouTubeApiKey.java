package vn.goctin.video.youtube;

import vn.goctin.InvalidInputException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.TRUNCATE_EXISTING;
import static java.nio.file.StandardOpenOption.WRITE;

/** Local secret storage for manual YouTube sync. No database or provider call. */
@Component
public final class YouTubeApiKey {
    private static final int MAX_KEY_LENGTH = 128;
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{20," + MAX_KEY_LENGTH + "}");
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");

    private final boolean localEnabled;
    private final String environmentKey;
    private final Path file;

    @Autowired
    public YouTubeApiKey(Environment env) {
        localEnabled = env.matchesProfiles("m4") && !env.matchesProfiles("demo")
                && LOOPBACK.contains(env.getProperty("server.address", ""));
        environmentKey = !localEnabled || env.acceptsProfiles(Profiles.of("test"))
                ? "" : env.getProperty("YOUTUBE_API_KEY", "").strip();
        file = localEnabled ? keyFile(env) : null;
    }

    YouTubeApiKey(boolean localEnabled, String environmentKey, Path file) {
        this.localEnabled = localEnabled;
        this.environmentKey = environmentKey == null ? "" : environmentKey.strip();
        this.file = file;
    }

    public boolean editable() {
        return localEnabled && environmentKey.isEmpty() && file != null;
    }

    public boolean configured() {
        return !credential().isEmpty();
    }

    String credential() {
        if (!localEnabled) return "";
        if (!environmentKey.isEmpty()) return valid(environmentKey) ? environmentKey : "";
        if (file == null) return "";
        try {
            if (!Files.isDirectory(file.getParent(), NOFOLLOW_LINKS)
                    || !Files.isRegularFile(file, NOFOLLOW_LINKS) || !privateFile(file)) return "";
            try (var stream = Files.newInputStream(file, READ, NOFOLLOW_LINKS)) {
                var bytes = stream.readNBytes(MAX_KEY_LENGTH + 3);
                if (bytes.length > MAX_KEY_LENGTH + 2) return "";
                var value = new String(bytes, StandardCharsets.US_ASCII).strip();
                return valid(value) ? value : "";
            }
        } catch (IOException | SecurityException ex) {
            return "";
        }
    }

    public synchronized void save(String input) throws IOException {
        if (!editable()) throw new InvalidInputException();
        String value = input == null ? "" : input.strip();
        if (!valid(value)) throw new InvalidInputException();
        Path staged = null;
        try {
            Path directory = file.getParent();
            ensureDirectory(directory);
            if (Files.exists(file, NOFOLLOW_LINKS) && !Files.isRegularFile(file, NOFOLLOW_LINKS)) {
                throw new IOException("Unexpected credential path");
            }
            staged = stage(directory);
            Files.writeString(staged, value, StandardCharsets.US_ASCII, WRITE, TRUNCATE_EXISTING);
            Files.move(staged, file, ATOMIC_MOVE, REPLACE_EXISTING);
        } catch (IOException | RuntimeException ex) {
            throw new IOException("Không thể lưu khóa YouTube cho người dùng này.");
        } finally {
            if (staged != null) {
                try { Files.deleteIfExists(staged); }
                catch (IOException | SecurityException ignored) { /* Staged file uses private permissions. */ }
            }
        }
    }

    public synchronized void clear() throws IOException {
        if (!editable()) throw new InvalidInputException();
        try {
            if (!Files.exists(file.getParent(), NOFOLLOW_LINKS)) return;
            if (!Files.isDirectory(file.getParent(), NOFOLLOW_LINKS)
                    || (Files.exists(file, NOFOLLOW_LINKS) && !Files.isRegularFile(file, NOFOLLOW_LINKS))) {
                throw new IOException("Unexpected credential path");
            }
            Files.deleteIfExists(file);
        } catch (IOException | SecurityException ex) {
            throw new IOException("Không thể xóa khóa YouTube cho người dùng này.");
        }
    }

    private static boolean valid(String value) {
        return KEY.matcher(value).matches();
    }

    private static Path keyFile(Environment env) {
        try {
            var override = env.getProperty("app.youtube.api-key-file", "").strip();
            if (!override.isEmpty()) {
                Path path = Path.of(override).normalize();
                return path.isAbsolute() && path.getParent() != null ? path : null;
            }
            if (env.acceptsProfiles(Profiles.of("test"))) return null;
            Path home = Path.of(System.getProperty("user.home")).toAbsolutePath().normalize();
            if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
                String local = System.getenv("LOCALAPPDATA");
                Path appData = local == null || local.isBlank() ? home.resolve("AppData/Local") : Path.of(local).normalize();
                if (!appData.isAbsolute() || !appData.startsWith(home)) return null;
                return appData.resolve("GocTin").resolve("youtube-api-key");
            }
            return home.resolve(".goctin").resolve("youtube-api-key");
        } catch (InvalidPathException | SecurityException ex) {
            return null;
        }
    }

    private static void ensureDirectory(Path directory) throws IOException {
        if (!Files.exists(directory, NOFOLLOW_LINKS)) {
            try {
                if (posix(directory.getParent())) {
                    Files.createDirectory(directory, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
                } else Files.createDirectory(directory);
            } catch (FileAlreadyExistsException alreadyCreated) {
                // Another local request/process created it. Verify it below.
            }
        }
        if (!Files.isDirectory(directory, NOFOLLOW_LINKS)) throw new IOException("Credential directory is not private storage");
    }

    private static Path stage(Path directory) throws IOException {
        if (posix(directory)) {
            return Files.createTempFile(directory, ".key-", ".tmp",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        Path temp = Files.createTempFile(directory, ".key-", ".tmp");
        try {
            var acl = Files.getFileAttributeView(temp, AclFileAttributeView.class, NOFOLLOW_LINKS);
            if (acl == null) throw new IOException("This filesystem cannot protect the credential");
            acl.setAcl(List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(acl.getOwner())
                    .setPermissions(EnumSet.allOf(AclEntryPermission.class)).build()));
            if (!privateFile(temp)) throw new IOException("This filesystem cannot protect the credential");
            return temp;
        } catch (IOException | RuntimeException ex) {
            Files.deleteIfExists(temp);
            throw ex;
        }
    }

    private static boolean posix(Path path) {
        return path != null && Files.getFileAttributeView(path, PosixFileAttributeView.class, NOFOLLOW_LINKS) != null;
    }

    private static boolean privateFile(Path path) throws IOException {
        if (posix(path)) {
            var permissions = Files.getPosixFilePermissions(path, NOFOLLOW_LINKS);
            return permissions.equals(PosixFilePermissions.fromString("rw-------"));
        }
        var acl = Files.getFileAttributeView(path, AclFileAttributeView.class, NOFOLLOW_LINKS);
        if (acl == null) return false;
        var owner = acl.getOwner();
        var entries = acl.getAcl();
        return !entries.isEmpty() && entries.stream().allMatch(entry ->
                entry.type() == AclEntryType.ALLOW && entry.principal().equals(owner));
    }
}
