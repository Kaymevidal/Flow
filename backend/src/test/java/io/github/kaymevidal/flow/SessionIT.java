package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.application.CreateAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SessionIT {

    private static final String PASSWORD = AuthenticatedClient.PASSWORD;

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private CreateAccount createAccount;

    @Autowired
    private JdbcClient jdbcClient;

    private int port;
    private Browser browser;
    private String email;
    private UUID userId;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void createPerson(@LocalServerPort int serverPort) {
        port = serverPort;
        browser = new Browser(port);
        email = UUID.randomUUID() + "@example.test";
        userId = createAccount.create(email, "Maria Silva", PASSWORD);
    }

    @Test
    void logsInTellsWhoItIsAndLogsOut() {
        assertStatus(browser.get("/session"), 401);

        assertStatus(browser.logIn("  " + email.toUpperCase() + " ", PASSWORD), 204);

        EntityExchangeResult<String> current = browser.get("/session");
        assertStatus(current, 200);
        assertThat(current.getResponseBody())
                .isEqualTo("{\"id\":\"%s\",\"name\":\"Maria Silva\",\"email\":\"%s\"}".formatted(userId, email));
        assertThat(storedSessions()).isEqualTo(1);
        assertStatus(browser.logOut(), 204);
        assertStatus(browser.get("/session"), 401);
        assertThat(storedSessions()).isZero();
    }

    @Test
    void refusesTheOldCookieAfterLogout() {
        browser.logIn(email, PASSWORD);
        String stolen = browser.cookies.get(Browser.SESSION);

        browser.logOut();
        browser.cookies.put(Browser.SESSION, stolen);

        assertStatus(browser.get("/session"), 401);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "00000000-0000-0000-0000-000000000000"})
    void refusesToLogInWithoutTheRightCsrfToken(String token) {
        browser.get("/session");

        EntityExchangeResult<String> result = browser.send(HttpMethod.POST, "/session",
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD), token.isEmpty() ? null : token);

        assertStatus(result, 403);
        assertThat(result.getResponseHeaders().getContentType().toString()).startsWith("application/problem+json");
        assertThat(browser.cookies).doesNotContainKey(Browser.SESSION);
        assertThat(storedSessions()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "00000000-0000-0000-0000-000000000000"})
    void refusesToLogOutWithoutTheRightCsrfToken(String token) {
        browser.logIn(email, PASSWORD);

        assertStatus(browser.send(HttpMethod.DELETE, "/session", null, token.isEmpty() ? null : token), 403);

        assertStatus(browser.get("/session"), 200);
    }

    @Test
    void givesANewSessionAndTokenAtEachLogin() {
        browser.logIn(email, PASSWORD);
        String first = browser.cookies.get(Browser.SESSION);
        String firstToken = browser.cookies.get(Browser.CSRF);

        assertStatus(browser.logIn(email, PASSWORD), 204);

        assertThat(browser.cookies.get(Browser.SESSION)).isNotEqualTo(first);
        assertThat(browser.cookies.get(Browser.CSRF)).isNotEqualTo(firstToken);
        assertThat(storedSessions()).isEqualTo(1);
        browser.cookies.put(Browser.SESSION, first);
        assertStatus(browser.get("/session"), 401);
    }

    @Test
    void refusesOversizedInputBeforeCheckingTheCredential() {
        browser.get("/session");

        // More refusals than the free failures: none of them may count as an attempt.
        for (int attempt = 0; attempt < 7; attempt++) {
            assertStatus(browser.logIn(email, "p".repeat(129)), 400);
        }
        assertStatus(browser.logIn(email, "p".repeat(300_000)), 400);

        assertStatus(browser.logIn(email, PASSWORD), 204);
    }

    /** Systems differ in how they encode an accent: one character, or a letter followed by a combining mark. */
    @Test
    void acceptsAnAccentedPasswordHoweverItsAccentsAreEncoded() {
        String composed = "cora\u00e7\u00e3o valente de le\u00e3o";
        String accented = UUID.randomUUID() + "@example.test";
        createAccount.create(accented, "Test", composed);

        assertStatus(browser.logIn(accented, Normalizer.normalize(composed, Normalizer.Form.NFD)), 204);
    }

    /** Fixation: an identifier planted by someone else must never become the authenticated one. */
    @Test
    void neverAdoptsASessionChosenByTheClient() {
        Browser attacker = new Browser(port);
        attacker.logIn(email, PASSWORD);
        String planted = attacker.cookies.get(Browser.SESSION);
        UUID victimId = createAccount.create("victim-" + email, "Victim", PASSWORD);
        browser.cookies.put(Browser.SESSION, planted);

        assertStatus(browser.logIn("victim-" + email, PASSWORD), 204);

        assertThat(browser.cookies.get(Browser.SESSION)).isNotEqualTo(planted);
        assertThat(browser.get("/session").getResponseBody()).contains(victimId.toString());
        assertStatus(attacker.get("/session"), 401);
    }

    @Test
    void answersTheSameForAnUnknownAccountAndAWrongPassword() {
        EntityExchangeResult<String> wrongPassword = browser.logIn(email, PASSWORD + "x");
        EntityExchangeResult<String> unknownAccount = browser.logIn("nobody-" + email, PASSWORD);

        assertStatus(wrongPassword, 401);
        assertStatus(unknownAccount, 401);
        assertThat(unknownAccount.getResponseBody()).isEqualTo(wrongPassword.getResponseBody())
                .doesNotContain(email);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"email\":\"a@example.test\",\"password\":\"x\",\"userId\":\"1\"}",
            "{\"email\":\"a@example.test\"}",
            "{\"email\":\"not-an-address\",\"password\":\"x\"}",
            "{\"email\":"})
    void rejectsMalformedOrUnknownInput(String body) {
        browser.get("/session");

        EntityExchangeResult<String> result =
                browser.send(HttpMethod.POST, "/session", body, browser.cookies.get(Browser.CSRF));

        assertStatus(result, 400);
        assertThat(result.getResponseBody()).doesNotContain("Exception", "org.springframework", "tools.jackson");
    }

    @Test
    void protectsTheCookies() {
        EntityExchangeResult<String> login = browser.logIn(email, PASSWORD);

        assertThat(login.getResponseHeaders().getOrEmpty(HttpHeaders.SET_COOKIE))
                .filteredOn(cookie -> cookie.startsWith("SESSION="))
                .singleElement().asString()
                .contains("HttpOnly", "Secure", "SameSite=Strict")
                .doesNotContain("Domain", "Max-Age", "Expires");
        assertThat(login.getResponseHeaders().getOrEmpty(HttpHeaders.SET_COOKIE))
                .filteredOn(cookie -> cookie.startsWith("XSRF-TOKEN="))
                .singleElement().asString()
                .contains("Secure", "SameSite=Strict")
                .doesNotContain("Domain", "HttpOnly");
        assertThat(login.getResponseHeaders().getCacheControl()).contains("no-store");
    }

    @Test
    void createsNoSessionForRefusedRequests() {
        long before = jdbcClient.sql("SELECT count(*) FROM flow.spring_session").query(Long.class).single();

        browser.get("/session");
        browser.get("/anything");

        assertThat(browser.cookies).containsOnlyKeys(Browser.CSRF);
        assertThat(jdbcClient.sql("SELECT count(*) FROM flow.spring_session").query(Long.class).single())
                .isEqualTo(before);
    }

    @Test
    void storesOnlyAnIdentifiedHash() {
        assertThat(jdbcClient.sql("SELECT password_hash FROM flow.password_credentials WHERE user_id = :id")
                .param("id", userId).query(String.class).single())
                .startsWith("{argon2id}$argon2id$v=19$m=19456,t=2,p=1$")
                .doesNotContain(PASSWORD);
    }

    private long storedSessions() {
        return jdbcClient.sql("SELECT count(*) FROM flow.spring_session WHERE principal_name = :name")
                .param("name", userId.toString()).query(Long.class).single();
    }

    private static void assertStatus(EntityExchangeResult<String> result, int status) {
        assertThat(result.getStatus().value()).isEqualTo(status);
    }
}
