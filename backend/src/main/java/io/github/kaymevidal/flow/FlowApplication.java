package io.github.kaymevidal.flow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// Excluded so that no default user with a generated password ever exists.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class FlowApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(FlowApplication.class);
        application.addInitializers(new RequiredDatabaseSettings());
        application.run(args);
    }
}
