package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@ApplicationTestWithoutDatabase
class HttpExposureTest {

    private RestTestClient client;

    @BeforeEach
    void connect(@LocalServerPort int port) {
        client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/env", "/beans", "/configprops", "/flyway", "/heapdump", "/loggers", "/shutdown",
            "/actuator", "/actuator/env"})
    void doesNotExposeAdministrativeEndpoints(String path) {
        client.get().uri(path).exchange().expectStatus().isNotFound();
    }

    @Test
    void describesErrorsWithoutInternalDetails() {
        client.get().uri("/unknown").exchange()
                .expectStatus().isNotFound()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(String.class)
                .value(body -> assertThat(body).doesNotContain("trace", "exception", "org.springframework"));
    }

    @Test
    void doesNotAllowOtherOrigins() {
        client.get().uri("/health/liveness").header(HttpHeaders.ORIGIN, "https://example.com").exchange()
                .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }
}
