package vn.goctin.video.youtube;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

@EnabledOnOs(OS.WINDOWS)
class WindowsOAuthVaultTest {
    @Test void windowsProtectsNewGrantAndLeavesTheLegacyCopyUntouched(@TempDir Path temp) throws Exception {
        Path directory = temp.resolve("oauth");
        var vault = new WindowsOAuthVault(directory);
        byte[] sample = OAuthFixture.GRANT.getBytes(UTF_8);
        assertThat(vault.load()).isNull();
        vault.save(sample);
        var current = directory.resolve("youtube-goctin.dpapi");
        assertThat(new String(Files.readAllBytes(current), UTF_8)).doesNotContain("fixture-refresh", "fixture-access");
        var reopened = new WindowsOAuthVault(directory);
        assertThat(reopened.load()).isEqualTo(sample);
        Files.copy(current, directory.resolve("youtube-ca-nhan.dpapi"));
        reopened.clear();
        assertThat(reopened.load()).isNull();
        assertThat(reopened.loadLegacy()).isEqualTo(sample);
    }
}
