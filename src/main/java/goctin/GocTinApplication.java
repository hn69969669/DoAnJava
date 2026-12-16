package goctin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import goctin.config.LocalLibrary;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GocTinApplication {
    public static void main(String[] args) {
        var app = new SpringApplication(GocTinApplication.class);
        app.addInitializers(new LocalLibrary());
        app.run(args);
    }
}
