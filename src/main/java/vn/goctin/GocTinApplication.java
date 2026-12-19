package vn.goctin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import vn.goctin.config.LocalLibrary;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GocTinApplication {
    public static void main(String[] args) {
        var app = new SpringApplication(GocTinApplication.class);
        app.addInitializers(new LocalLibrary());
        app.run(args);
    }
}
