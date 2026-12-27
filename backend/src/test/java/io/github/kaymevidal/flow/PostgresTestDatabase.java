package io.github.kaymevidal.flow;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Provides disposable databases running the same image as infra/compose.yaml. */
public final class PostgresTestDatabase {

    private static final String IMAGE = "postgres:18.7";

    /** Same user as the local environment. PostgreSQL gives precedence to a schema named after the user. */
    private static final String USERNAME = "flow";

    private PostgresTestDatabase() {
    }

    public static PostgreSQLContainer create() {
        return new PostgreSQLContainer(IMAGE).withUsername(USERNAME);
    }

    /** Fills the variables the application requires, exercising its real configuration contract. */
    public static void configureApplication(DynamicPropertyRegistry registry, PostgreSQLContainer database) {
        registry.add("FLOW_DATABASE_URL", database::getJdbcUrl);
        registry.add("FLOW_DATABASE_USERNAME", database::getUsername);
        registry.add("FLOW_DATABASE_PASSWORD", database::getPassword);
    }
}
