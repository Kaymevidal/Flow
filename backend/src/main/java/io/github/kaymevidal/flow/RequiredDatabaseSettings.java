package io.github.kaymevidal.flow;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Stops the startup when a database setting refers to an undefined variable.
 *
 * <p>Without this check Spring Boot would use the unresolved placeholder itself as the value, and the mistake would
 * only surface later as a misleading authentication error.
 */
class RequiredDatabaseSettings implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        context.getEnvironment().setRequiredProperties(
                "spring.datasource.url",
                "spring.datasource.username",
                "spring.datasource.password");
    }
}
