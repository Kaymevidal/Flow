package io.github.kaymevidal.flow;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.AbstractDataSource;

/** Starts the real application and HTTP server, replacing only what needs a database. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.autoconfigure.exclude="
                        + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                        + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
                // The periodic removal of expired sessions would only log failures here.
                "spring.session.jdbc.cleanup-cron=-" })
@Import(ApplicationTestWithoutDatabase.StubConfiguration.class)
@interface ApplicationTestWithoutDatabase {

    @TestConfiguration(proxyBeanMethods = false)
    class StubConfiguration {

        /** Lets the beans that need a database exist, and fails whatever actually tries to use it. */
        @Bean
        DataSource dataSource() {
            return new AbstractDataSource() {
                @Override
                public Connection getConnection() throws SQLException {
                    throw new SQLException("There is no database in this test");
                }

                @Override
                public Connection getConnection(String username, String password) throws SQLException {
                    return getConnection();
                }
            };
        }

        /** The bean name defines the health component name, "db", used by the readiness group. */
        @Bean
        DatabaseHealthStub dbHealthIndicator() {
            return new DatabaseHealthStub();
        }
    }
}
