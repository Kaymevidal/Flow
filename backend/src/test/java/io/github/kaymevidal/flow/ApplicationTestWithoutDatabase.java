package io.github.kaymevidal.flow;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Starts the real application and HTTP server, replacing only what needs a database. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "spring.autoconfigure.exclude="
                + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration")
@Import(ApplicationTestWithoutDatabase.StubConfiguration.class)
@interface ApplicationTestWithoutDatabase {

    @TestConfiguration(proxyBeanMethods = false)
    class StubConfiguration {

        /** The bean name defines the health component name, "db", used by the readiness group. */
        @Bean
        DatabaseHealthStub dbHealthIndicator() {
            return new DatabaseHealthStub();
        }
    }
}
