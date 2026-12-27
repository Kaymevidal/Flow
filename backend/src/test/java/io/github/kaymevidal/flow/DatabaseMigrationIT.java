package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.UseMainMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(useMainMethod = UseMainMethod.ALWAYS)
class DatabaseMigrationIT {

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private Flyway flyway;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @Test
    void connectsToTheSupportedPostgresVersion() {
        int versionNumber = jdbcClient.sql("SELECT current_setting('server_version_num')::int")
                .query(Integer.class).single();

        assertThat(versionNumber / 10_000).isEqualTo(18);
    }

    @Test
    void appliesEveryMigrationOnStartup() {
        assertThat(flyway.info().applied()).isNotEmpty();
        assertThat(flyway.info().pending()).isEmpty();
    }

    @Test
    void createsTheFlowSchema() {
        boolean schemaExists = jdbcClient.sql("SELECT to_regnamespace('flow') IS NOT NULL")
                .query(Boolean.class).single();

        assertThat(schemaExists).isTrue();
    }

    @Test
    void startsWithoutAnyAccount() {
        assertThat(jdbcClient.sql("SELECT count(*) FROM flow.users").query(Long.class).single()).isZero();
    }

    @Test
    void hasNothingLeftToApplyWhenRunAgain() {
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }
}
