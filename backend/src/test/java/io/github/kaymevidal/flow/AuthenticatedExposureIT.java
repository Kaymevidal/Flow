package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.kaymevidal.flow.identity.application.CreateAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Being logged in opens nothing beyond the application's own routes. */
@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class AuthenticatedExposureIT {

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private CreateAccount createAccount;

    private AuthenticatedClient person;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void logIn(@LocalServerPort int port) {
        person = AuthenticatedClient.logInNewUser(createAccount, port);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/env", "/beans", "/configprops", "/flyway", "/heapdump", "/loggers", "/shutdown",
            "/actuator", "/actuator/env"})
    void doesNotExposeAdministrativeEndpoints(String path) {
        person.http().get().uri(path).exchange().expectStatus().isNotFound();
    }

    @Test
    void describesErrorsWithoutInternalDetails() {
        person.http().get().uri("/unknown").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(String.class)
                .value(body -> assertThat(body).doesNotContain("trace", "exception", "org.springframework"));
    }

    @Test
    void keepsTwoUsersApart(@LocalServerPort int port) {
        AuthenticatedClient other = AuthenticatedClient.logInNewUser(createAccount, port);

        for (AuthenticatedClient client : new AuthenticatedClient[] {person, other}) {
            client.http().get().uri("/session").exchange()
                    .expectStatus().isOk()
                    .expectBody(String.class)
                    .isEqualTo("{\"id\":\"%s\",\"name\":\"Test Person\",\"email\":\"%s\"}"
                            .formatted(client.userId(), client.email()));
        }
    }
}
