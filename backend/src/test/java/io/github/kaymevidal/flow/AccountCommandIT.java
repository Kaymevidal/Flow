package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import io.github.kaymevidal.flow.identity.AccountCommands;
import io.github.kaymevidal.flow.identity.application.AccountAlreadyExistsException;
import io.github.kaymevidal.flow.identity.application.CreateFirstAccount;
import io.github.kaymevidal.flow.identity.application.InvalidPasswordException;
import io.github.kaymevidal.flow.identity.application.ResetPassword;
import io.github.kaymevidal.flow.identity.application.UnknownAccountException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * The use cases of the local commands, in an application started as the command starts it, next to the running server
 * of the test, as two processes on the same database. The dialogue is covered by AccountCommandLineTest.
 */
@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class AccountCommandIT {

    private static final String PASSWORD = AuthenticatedClient.PASSWORD;
    private static final String NEW_PASSWORD = "a completely different passphrase";
    private static final String EMAIL = "person@example.test";

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ApplicationContext server;

    private ConfigurableApplicationContext command;
    private CreateFirstAccount createFirstAccount;
    private ResetPassword resetPassword;
    private int port;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void startTheCommand(@LocalServerPort int serverPort) throws IOException {
        port = serverPort;
        jdbcClient.sql("""
                TRUNCATE flow.users, flow.password_credentials, flow.spring_session, flow.audit_entries CASCADE""")
                .update();
        // A port that is taken: the command would fail to start if it tried to listen.
        try (ServerSocket taken = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            command = FlowApplication.commandApplication().run(
                    "--server.port=" + taken.getLocalPort(),
                    "--FLOW_DATABASE_URL=" + DATABASE.getJdbcUrl(),
                    "--FLOW_DATABASE_USERNAME=" + DATABASE.getUsername(),
                    "--FLOW_DATABASE_PASSWORD=" + DATABASE.getPassword());
        }
        createFirstAccount = command.getBean(CreateFirstAccount.class);
        resetPassword = command.getBean(ResetPassword.class);
    }

    @AfterEach
    void stopTheCommand() {
        command.close();
    }

    @Test
    void runsWithoutAnythingOfTheWebServer() {
        assertThat(command).isNotInstanceOf(WebServerApplicationContext.class);
        assertThat(command.getBeansOfType(SecurityFilterChain.class)).isEmpty();
        assertThat(command.getBeansOfType(AccountCommands.class)).hasSize(1);
    }

    @Test
    void leavesTheServerWithoutAnyWayToTheCommands() {
        assertThat(server.getBeansOfType(AccountCommands.class)).isEmpty();
        assertThat(server.getBeansOfType(CreateFirstAccount.class)).isEmpty();
        assertThat(server.getBeansOfType(ResetPassword.class)).isEmpty();
        assertThat(server.getBeanNamesForType(SecurityFilterChain.class))
                .contains("healthSecurity", "applicationSecurity");
        assertThat(server.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class)
                .getHandlerMethods().keySet())
                .extracting(Object::toString)
                .anySatisfy(route -> assertThat(route).contains("/session"))
                .noneSatisfy(route -> assertThat(route).containsPattern("(?i)account|password|user"));
    }

    @Test
    void createsTheFirstAccount() {
        assertThat(createFirstAccount.isAvailable()).isTrue();

        UUID id = createFirstAccount.create("  Person@Example.TEST ", "  Maria da Silva ", PASSWORD);

        assertThat(jdbcClient.sql("SELECT email, display_name FROM flow.users WHERE id = :id")
                .param("id", id).query().singleRow())
                .containsEntry("email", EMAIL).containsEntry("display_name", "Maria da Silva");
        assertThat(hash()).startsWith("{argon2id}").doesNotContain(PASSWORD);
        assertThat(jdbcClient.sql("SELECT operation, actor_type, channel, user_id FROM flow.audit_entries")
                .query().listOfRows())
                .extracting(row -> row.get("operation"), row -> row.get("actor_type"), row -> row.get("channel"),
                        row -> row.get("user_id"))
                .containsExactly(tuple("ACCOUNT_CREATED", "SYSTEM", "SYSTEM", id));
        Browser browser = new Browser(port);
        assertThat(browser.logIn(EMAIL, PASSWORD).getStatus().value()).isEqualTo(204);
        assertThat(browser.get("/session").getResponseBody()).contains("\"name\":\"Maria da Silva\"");
    }

    @Test
    void refusesASecondAccount() {
        createFirstAccount.create(EMAIL, "Maria", PASSWORD);

        assertThat(createFirstAccount.isAvailable()).isFalse();
        assertThatThrownBy(() -> createFirstAccount.create("other@example.test", "Other", PASSWORD))
                .isInstanceOf(AccountAlreadyExistsException.class)
                .hasMessageNotContaining("@");

        assertThat(accounts()).isEqualTo(1);
    }

    /** The first creation stays uncommitted until the second is seen waiting for it: no luck involved. */
    @Test
    void createsExactlyOneAccountWhenTwoCommandsRunAtOnce() throws Exception {
        TransactionTemplate transaction = command.getBean(TransactionTemplate.class);
        CompletableFuture<UUID> second = new CompletableFuture<>();
        transaction.executeWithoutResult(status -> {
            createFirstAccount.create(EMAIL, "Maria", PASSWORD);
            Thread.ofPlatform().start(() -> {
                try {
                    second.complete(createFirstAccount.create("other@example.test", "Other", PASSWORD));
                } catch (RuntimeException exception) {
                    second.completeExceptionally(exception);
                }
            });
            waitUntilBlockedOnTheLock(second);
        });

        assertThatThrownBy(() -> second.get(30, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .hasCauseInstanceOf(AccountAlreadyExistsException.class);
        assertThat(accounts()).isEqualTo(1);
    }

    @Test
    void resetsThePasswordAndEndsEverySessionOfThePerson() {
        UUID id = createFirstAccount.create(EMAIL, "Maria", PASSWORD);
        Browser first = loggedIn(PASSWORD);
        Browser second = loggedIn(PASSWORD);
        jdbcClient.sql("DELETE FROM flow.audit_entries").update();
        String oldHash = hash();

        resetPassword.reset(" PERSON@example.test", NEW_PASSWORD);

        assertThat(hash()).startsWith("{argon2id}").isNotEqualTo(oldHash);
        assertThat(first.get("/session").getStatus().value()).isEqualTo(401);
        assertThat(second.get("/session").getStatus().value()).isEqualTo(401);
        assertThat(sessions()).isZero();
        assertThat(jdbcClient.sql("SELECT count(*) FROM flow.spring_session_attributes")
                .query(Long.class).single()).isZero();
        assertThat(jdbcClient.sql("""
                        SELECT operation, actor_type, channel, user_id, target_id,
                            array_length(changed_fields, 1) AS fields
                        FROM flow.audit_entries""").query().listOfRows())
                .extracting(row -> row.get("operation"), row -> row.get("actor_type"), row -> row.get("channel"),
                        row -> row.get("user_id"), row -> row.get("target_id"), row -> row.get("fields"))
                .containsExactly(tuple("PASSWORD_RESET", "SYSTEM", "SYSTEM", id, id, null));
        assertThat(new Browser(port).logIn(EMAIL, PASSWORD).getStatus().value()).isEqualTo(401);
        loggedIn(NEW_PASSWORD);
    }

    @Test
    void changesNothingWhenTheResetCannotBeAudited() {
        createFirstAccount.create(EMAIL, "Maria", PASSWORD);
        Browser browser = loggedIn(PASSWORD);
        String oldHash = hash();
        jdbcClient.sql("ALTER TABLE flow.audit_entries ADD CONSTRAINT refuse_all CHECK (false) NOT VALID").update();
        try {
            assertThatThrownBy(() -> resetPassword.reset(EMAIL, NEW_PASSWORD)).isInstanceOf(RuntimeException.class);
        } finally {
            jdbcClient.sql("ALTER TABLE flow.audit_entries DROP CONSTRAINT refuse_all").update();
        }

        assertThat(hash()).isEqualTo(oldHash);
        assertThat(browser.get("/session").getStatus().value()).isEqualTo(200);
    }

    @Test
    void changesNothingForAnUnknownAddressOrARefusedPassword() {
        createFirstAccount.create(EMAIL, "Maria", PASSWORD);
        Browser browser = loggedIn(PASSWORD);
        String oldHash = hash();
        long entries = auditEntries();

        assertThat(resetPassword.isKnown("nobody@example.test")).isFalse();
        assertThatThrownBy(() -> resetPassword.reset("nobody@example.test", NEW_PASSWORD))
                .isInstanceOf(UnknownAccountException.class);
        assertThatThrownBy(() -> resetPassword.reset(EMAIL, "x".repeat(30)))
                .isInstanceOf(InvalidPasswordException.class);

        assertThat(hash()).isEqualTo(oldHash);
        assertThat(auditEntries()).isEqualTo(entries);
        assertThat(browser.get("/session").getStatus().value()).isEqualTo(200);
    }

    private Browser loggedIn(String password) {
        Browser browser = new Browser(port);
        assertThat(browser.logIn(EMAIL, password).getStatus().value()).isEqualTo(204);
        assertThat(browser.get("/session").getStatus().value()).isEqualTo(200);
        return browser;
    }

    private void waitUntilBlockedOnTheLock(CompletableFuture<?> other) {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        // The server context has its own connections, outside the transaction of the command.
        while (serverQuery("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted") == 0) {
            assertThat(other).isNotDone();
            assertThat(System.nanoTime()).isLessThan(deadline);
            Thread.onSpinWait();
        }
    }

    private long serverQuery(String sql) {
        return jdbcClient.sql(sql).query(Long.class).single();
    }

    private String hash() {
        return jdbcClient.sql("SELECT password_hash FROM flow.password_credentials").query(String.class).single();
    }

    private long accounts() {
        return serverQuery("SELECT count(*) FROM flow.users");
    }

    private long sessions() {
        return serverQuery("SELECT count(*) FROM flow.spring_session");
    }

    private long auditEntries() {
        return serverQuery("SELECT count(*) FROM flow.audit_entries");
    }
}
