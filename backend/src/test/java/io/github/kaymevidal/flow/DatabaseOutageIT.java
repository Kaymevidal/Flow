package io.github.kaymevidal.flow;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Uses its own database because it stops it. */
@Testcontainers
@DirtiesContext
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class DatabaseOutageIT {

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    private RestTestClient client;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void connect(@LocalServerPort int port) {
        client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    @Test
    void staysAliveButStopsBeingReadyWhenTheDatabaseGoesAway() {
        assertStatus("/health/readiness", HttpStatus.OK);

        DATABASE.stop();

        assertStatus("/health/readiness", HttpStatus.SERVICE_UNAVAILABLE);
        assertStatus("/health/liveness", HttpStatus.OK);
    }

    private void assertStatus(String path, HttpStatus expectedStatus) {
        client.get().uri(path).exchange().expectStatus().isEqualTo(expectedStatus);
    }
}
