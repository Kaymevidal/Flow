package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

/** Reads the real application.yaml. No connection is opened: the pool only connects on first use. */
class DatabaseSettingsTest {

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withInitializer(context -> context.getEnvironment().getPropertySources()
                    .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME))
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withInitializer(new RequiredDatabaseSettings())
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class));

    @Test
    void takesDatabaseSettingsFromTheEnvironment() {
        application.withPropertyValues(
                "FLOW_DATABASE_URL=jdbc:postgresql://127.0.0.1:5432/example",
                "FLOW_DATABASE_USERNAME=example-user",
                "FLOW_DATABASE_PASSWORD=example-password").run(context -> {
                    DataSourceProperties settings = context.getBean(DataSourceProperties.class);
                    assertThat(settings.getUrl()).isEqualTo("jdbc:postgresql://127.0.0.1:5432/example");
                    assertThat(settings.getUsername()).isEqualTo("example-user");
                    assertThat(settings.getPassword()).isEqualTo("example-password");
                });
    }

    @Test
    void refusesToStartWhenAVariableIsMissing() {
        application.withPropertyValues(
                "FLOW_DATABASE_URL=jdbc:postgresql://127.0.0.1:5432/example",
                "FLOW_DATABASE_USERNAME=example-user").run(context ->
                    assertThat(context).getFailure().hasMessageContaining("FLOW_DATABASE_PASSWORD"));
    }
}
