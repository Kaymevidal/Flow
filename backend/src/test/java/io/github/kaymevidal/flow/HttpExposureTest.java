package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.client.RestTestClient;

@ApplicationTestWithoutDatabase
class HttpExposureTest {

    private RestTestClient client;
    private int serverPort;

    @BeforeEach
    void connect(@LocalServerPort int port) {
        serverPort = port;
        client = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/env", "/beans", "/configprops", "/flyway", "/heapdump", "/loggers", "/shutdown",
            "/actuator", "/actuator/env"})
    void doesNotExposeAdministrativeEndpoints(String path) {
        // Anonymous callers learn nothing; AuthenticatedExposureIT proves there is nothing behind these paths.
        client.get().uri(path).exchange().expectStatus().isUnauthorized();
    }

    @Test
    void describesErrorsWithoutInternalDetails() {
        client.get().uri("/unknown").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(String.class)
                .value(body -> assertThat(body).doesNotContain("trace", "exception", "org.springframework"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/health", "/health/liveness"})
    void healthNeitherAsksForNorCreatesAnySessionOrToken(String path) {
        client.get().uri(path).exchange()
                .expectStatus().isOk()
                .expectHeader().doesNotExist(HttpHeaders.SET_COOKIE);
    }

    @Test
    void opensNoOtherMethodOnHealth() {
        client.post().uri("/health").exchange().expectStatus().isForbidden();
    }

    @Test
    void handsOutTheTokenNeededToLogInEvenWhenRefusing() {
        client.get().uri("/session").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectHeader().valueMatches(HttpHeaders.SET_COOKIE, "XSRF-TOKEN=.*Secure.*SameSite=Strict.*")
                .expectHeader().valueMatches(HttpHeaders.CACHE_CONTROL, ".*no-store.*")
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader().valueEquals("X-Frame-Options", "DENY");
    }

    @Test
    void offersNoFormOrBasicAuthentication() {
        client.get().uri("/login").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().doesNotExist(HttpHeaders.WWW_AUTHENTICATE);
    }

    @Test
    void createsNoDefaultUser(@Autowired ApplicationContext context) {
        assertThat(context.getBeansOfType(UserDetailsService.class)).isEmpty();
    }

    @Test
    void doesNotAllowOtherOrigins() {
        client.get().uri("/health/liveness").header(HttpHeaders.ORIGIN, "https://example.com").exchange()
                .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    @ParameterizedTest
    @CsvSource({"127.0.0.1, 200", "LocalHost, 200", "attacker.example, 400"})
    void answersOnlyToItsOwnNames(String host, int expectedStatus) throws IOException {
        assertThat(statusFor(host)).isEqualTo(expectedStatus);
    }

    /** A raw connection, because the JDK client does not let the Host header be chosen. */
    private int statusFor(String host) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", serverPort)) {
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write(("GET /health/liveness HTTP/1.1\r\nHost: " + host + ":" + serverPort
                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return Integer.parseInt(response.split(" ")[1]);
        }
    }
}
