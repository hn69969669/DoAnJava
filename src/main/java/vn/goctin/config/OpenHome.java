package vn.goctin.config;

import java.io.IOException;
import java.nio.file.Path;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.open-browser", havingValue = "true")
final class OpenHome {
    @EventListener
    void ready(ApplicationReadyEvent event) {
        var env = event.getApplicationContext().getEnvironment();
        int port = env.getRequiredProperty("local.server.port", Integer.class);
        String url = "http://127.0.0.1:" + port + "/";
        try {
            var explorer = Path.of(System.getenv("SystemRoot"), "explorer.exe");
            new ProcessBuilder(explorer.toString(), url).start();
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger(OpenHome.class).warn("Mở Góc Tin tại {}", url);
        }
    }
}
