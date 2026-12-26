package io.github.kaymevidal.flow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class FlowApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(FlowApplication.class);
        application.addInitializers(new RequiredDatabaseSettings());
        application.run(args);
    }
}
