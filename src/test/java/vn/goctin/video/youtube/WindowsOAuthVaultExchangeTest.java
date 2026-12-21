package vn.goctin.video.youtube;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowsOAuthVaultExchangeTest {
    private static final String OUTPUT_FLUSHED = "fixture-partial-output-flushed";
    @Test
    void timeoutStopsProcessThatNeverAnswers() throws Exception {
        Process worker = worker("hang");
        try {
            assertThrows(IOException.class,
                    () -> WindowsOAuthVault.exchange(worker, new byte[]{1}, Duration.ofMillis(100)));
            worker.onExit().get(5, TimeUnit.SECONDS);
        } finally {
            worker.destroyForcibly();
        }
    }

    @Test
    void failedProcessCannotReturnItsPartialBytes() throws Exception {
        Process worker = worker("fail");
        try {
            assertThrows(IOException.class,
                    () -> WindowsOAuthVault.exchange(worker, new byte[]{1}, Duration.ofSeconds(15)));
            int exit = worker.onExit().get(5, TimeUnit.SECONDS).exitValue();
            String diagnostics;
            try (var stderr = worker.getErrorStream()) {
                diagnostics = new String(stderr.readAllBytes(), StandardCharsets.UTF_8).strip();
            }
            assertEquals(7, exit, () -> "Fixture did not reach its intended exit: " + diagnostics);
            assertTrue(diagnostics.lines().anyMatch(OUTPUT_FLUSHED::equals),
                    "Fixture exited without confirming that it flushed partial bytes");
        } finally {
            worker.destroyForcibly();
        }
    }

    private static Process worker(String mode) throws Exception {
        String executable = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows")
                ? "java.exe" : "java";
        Path java = Path.of(System.getProperty("java.home"), "bin", executable);
        Path classpath = Path.of(PipeFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        // Windows may convert Java launcher arguments through the native code page.
        // Give it an ASCII classpath and let ProcessBuilder set the Unicode directory directly.
        return new ProcessBuilder(java.toString(), "-cp", ".", PipeFixture.class.getName(), mode)
                .directory(classpath.toFile()).start();
    }

    public static final class PipeFixture {
        public static void main(String[] args) throws Exception {
            if (args[0].equals("hang")) {
                Thread.sleep(Duration.ofMinutes(1));
                return;
            }
            // A nonzero exit must discard data even if the native helper wrote bytes first.
            System.in.readAllBytes();
            System.out.write(new byte[]{1, 2, 3});
            System.out.flush();
            System.err.println(OUTPUT_FLUSHED);
            System.err.flush();
            System.exit(7);
        }
    }
}
