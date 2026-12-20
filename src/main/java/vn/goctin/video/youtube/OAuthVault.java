package vn.goctin.video.youtube;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/** The serialized grant is never part of H2, its backups or the project folder. */
interface OAuthVault {
    byte[] load() throws IOException;
    void save(byte[] value) throws IOException;
    void clear() throws IOException;
    default String version() throws IOException { return ""; }
    default boolean persistent() { return false; }
    default boolean legacyAvailable() { return false; }
    default byte[] loadLegacy() throws IOException { return null; }

    static OAuthVault currentUser() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            // Do not silently persist a Google refresh token as plaintext.
            return new OAuthVault() {
                public byte[] load() { return null; }
                public void save(byte[] value) { /* the provider keeps the current grant in memory */ }
                public void clear() {}
            };
        }
        String root = System.getenv("LOCALAPPDATA");
        if (root == null || root.isBlank()) return null;
        try {
            Path home = Path.of(System.getProperty("user.home")).toAbsolutePath().normalize();
            Path local = Path.of(root).normalize();
            if (!local.isAbsolute() || !local.startsWith(home)) return null;
            return new WindowsOAuthVault(local.resolve("GocTin").resolve("oauth"));
        } catch (IllegalArgumentException | SecurityException e) {
            return null;
        }
    }
}
