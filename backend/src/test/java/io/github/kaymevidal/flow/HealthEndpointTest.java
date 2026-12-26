package io.github.kaymevidal.flow;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;

@ApplicationTestWithoutDatabase
class HealthEndpointTest {

    private static final String STATUS_UP = "{\"status\":\"UP\"}";
    private static final String STATUS_DOWN = "{\"status\":\"DOWN\"}";

    @Autowired
    private DatabaseHealthStub database;

    private RestTestClient client;

    @BeforeEach
    void connectWithDatabaseAvailable(@LocalServerPort int port) {
        client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        database.becomeAvailable();
    }

    @Test
    void reportsApplicationAndDatabaseAsAvailable() {
        assertHealth("/health/liveness", HttpStatus.OK, STATUS_UP);
        assertHealth("/health/readiness", HttpStatus.OK, STATUS_UP);
    }

    @Test
    void keepsApplicationAliveWhenDatabaseIsUnavailable() {
        database.becomeUnavailable();

        assertHealth("/health/liveness", HttpStatus.OK, STATUS_UP);
    }

    @Test
    void reportsNotReadyWithoutRevealingTheCauseWhenDatabaseIsUnavailable() {
        database.becomeUnavailable();

        assertHealth("/health/readiness", HttpStatus.SERVICE_UNAVAILABLE, STATUS_DOWN);
    }

    /** Compares the whole body, so any additional detail in the response fails the test. */
    private void assertHealth(String path, HttpStatus expectedStatus, String expectedBody) {
        client.get().uri(path).exchange()
                .expectStatus().isEqualTo(expectedStatus)
                .expectBody(String.class).isEqualTo(expectedBody);
    }
}
