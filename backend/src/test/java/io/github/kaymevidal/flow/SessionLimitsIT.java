package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.github.kaymevidal.flow.identity.application.CreateAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Time limits. The application clock is moved for the rules of the application; inactivity is measured by Spring
 * Session with the system clock, so there the stored instants are moved into the past.
 */
@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(SessionLimitsIT.ClockConfiguration.class)
class SessionLimitsIT {

    private static final String PASSWORD = AuthenticatedClient.PASSWORD;

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private CreateAccount createAccount;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private JdbcIndexedSessionRepository sessionRepository;

    @Autowired
    private MutableClock clock;

    private int port;
    private Browser browser;
    private String email;
    private UUID userId;

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfiguration {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void createPerson(@LocalServerPort int serverPort) {
        clock.reset();
        port = serverPort;
        browser = new Browser(port);
        email = UUID.randomUUID() + "@example.test";
        userId = createAccount.create(email, "Test Person", PASSWORD);
    }

    @Test
    void endsASessionAfterEightHoursWithoutUse() {
        browser.logIn(email, PASSWORD);
        assertThat(jdbcClient.sql("SELECT max_inactive_interval FROM flow.spring_session WHERE principal_name = :name")
                .param("name", userId.toString()).query(Integer.class).single())
                .isEqualTo((int) Duration.ofHours(8).toSeconds());

        leaveIdleFor(Duration.ofHours(8).minusMinutes(1));
        assertStatus(browser.get("/session"), 200);

        leaveIdleFor(Duration.ofHours(8).plusMinutes(1));
        assertStatus(browser.get("/session"), 401);
    }

    @Test
    void endsASessionSevenDaysAfterItsCreationHoweverMuchItIsUsed() {
        browser.logIn(email, PASSWORD);

        clock.advance(Duration.ofDays(7).minusMinutes(1));
        assertStatus(browser.get("/session"), 200);
        clock.advance(Duration.ofMinutes(2));
        assertStatus(browser.get("/session"), 401);

        assertThat(storedSessions()).isZero();
        assertThat(jdbcClient.sql("""
                        SELECT count(*) FROM flow.audit_entries
                        WHERE user_id = :id AND operation = 'SESSION_EXPIRED' AND actor_type = 'SYSTEM'""")
                .param("id", userId).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void removesExpiredSessionsFromTheDatabase() {
        browser.logIn(email, PASSWORD);
        String primaryId = jdbcClient.sql("SELECT primary_id FROM flow.spring_session WHERE principal_name = :name")
                .param("name", userId.toString()).query(String.class).single();
        leaveIdleFor(Duration.ofHours(9));

        sessionRepository.cleanUpExpiredSessions();

        assertThat(storedSessions()).isZero();
        assertThat(jdbcClient.sql("SELECT count(*) FROM flow.spring_session_attributes WHERE session_primary_id = :id")
                .param("id", primaryId).query(Long.class).single()).isZero();
    }

    @Test
    void delaysAttemptsAfterRepeatedFailuresWithoutLockingTheAccount() {
        clock.stop();
        for (int attempt = 0; attempt < 5; attempt++) {
            assertStatus(browser.logIn(email, "wrong password, long enough"), 401);
        }

        assertRefusedFor(browser.logIn(email, PASSWORD), "1");
        assertRefusedFor(browser.logIn(email.toUpperCase(), PASSWORD), "1");

        clock.advance(Duration.ofSeconds(1));
        assertStatus(browser.logIn(email, PASSWORD), 204);
        assertStatus(browser.logIn(email, "wrong password, long enough"), 401);
    }

    @Test
    void delaysAnUnknownAddressInTheSameWay() {
        clock.stop();
        for (int attempt = 0; attempt < 5; attempt++) {
            assertStatus(browser.logIn("nobody-" + email, PASSWORD), 401);
        }

        assertRefusedFor(browser.logIn("nobody-" + email, PASSWORD), "1");
    }

    @Test
    void doesNotLetSimultaneousAttemptsPassTheLimit() throws Exception {
        clock.stop();
        int requests = 24;
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> attempts = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            Browser client = new Browser(port);
            client.get("/session");
            attempts.add(() -> {
                start.await();
                return client.logIn(email, "wrong password, long enough").getStatus().value();
            });
        }

        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(requests)) {
            List<Future<Integer>> results = attempts.stream().map(executor::submit).toList();
            start.countDown();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
        }

        assertThat(statuses).containsOnly(401, 429);
        assertThat(statuses.stream().filter(status -> status == 401).count()).isBetween(1L, 5L);
    }

    private void leaveIdleFor(Duration idle) {
        jdbcClient.sql("""
                        UPDATE flow.spring_session
                        SET last_access_time = last_access_time - :idle, expiry_time = expiry_time - :idle
                        WHERE principal_name = :name""")
                .param("idle", idle.toMillis())
                .param("name", userId.toString())
                .update();
    }

    private long storedSessions() {
        return jdbcClient.sql("SELECT count(*) FROM flow.spring_session WHERE principal_name = :name")
                .param("name", userId.toString()).query(Long.class).single();
    }

    private static void assertRefusedFor(EntityExchangeResult<String> result, String seconds) {
        assertStatus(result, 429);
        assertThat(result.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo(seconds);
    }

    private static void assertStatus(EntityExchangeResult<String> result, int status) {
        assertThat(result.getStatus().value()).isEqualTo(status);
    }
}
