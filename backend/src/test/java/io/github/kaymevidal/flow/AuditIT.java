package io.github.kaymevidal.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.github.kaymevidal.flow.audit.AuditEntry;
import io.github.kaymevidal.flow.audit.AuditEntry.ActorType;
import io.github.kaymevidal.flow.audit.AuditEntry.Channel;
import io.github.kaymevidal.flow.audit.AuditEntry.Outcome;
import io.github.kaymevidal.flow.audit.AuditTrail;
import io.github.kaymevidal.flow.identity.application.CreateAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class AuditIT {

    private static final String PASSWORD = AuthenticatedClient.PASSWORD;

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private CreateAccount createAccount;

    @Autowired
    private AuditTrail auditTrail;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcClient jdbcClient;

    private Browser browser;
    private String email;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void prepare(@LocalServerPort int port) {
        browser = new Browser(port);
        email = UUID.randomUUID() + "@example.test";
        jdbcClient.sql("DELETE FROM flow.audit_entries").update();
    }

    @Test
    void recordsEveryIdentityOperationWithMetadataOnly() {
        UUID userId = createAccount.create(email, "Test Person", PASSWORD);
        browser.logIn(email, "wrong password, long enough");
        browser.logIn(email, PASSWORD);
        browser.logOut();

        assertThat(jdbcClient.sql("""
                        SELECT operation, user_id, actor_type, channel, outcome, target_type, target_id
                        FROM flow.audit_entries ORDER BY occurred_at""")
                .query().listOfRows())
                .extracting(row -> row.get("operation"), row -> row.get("user_id"), row -> row.get("actor_type"),
                        row -> row.get("channel"), row -> row.get("outcome"), row -> row.get("target_type"),
                        row -> row.get("target_id"))
                .containsExactly(
                        tuple("ACCOUNT_CREATED", userId, "SYSTEM", "SYSTEM", "SUCCESS", "USER", userId),
                        tuple("LOGIN_FAILED", userId, "PERSON", "WEB", "FAILURE", null, null),
                        tuple("LOGIN_SUCCEEDED", userId, "PERSON", "WEB", "SUCCESS", null, null),
                        tuple("LOGGED_OUT", userId, "PERSON", "WEB", "SUCCESS", null, null));
    }

    @Test
    void doesNotKeepWhatWasTypedForAnUnknownAccount() {
        browser.logIn(email, PASSWORD);

        List<String> rows = jdbcClient.sql("SELECT a::text FROM flow.audit_entries a").query(String.class).list();

        assertThat(rows).singleElement().asString()
                .contains("LOGIN_FAILED").doesNotContain(email, PASSWORD);
        assertThat(jdbcClient.sql("SELECT count(*) FROM flow.audit_entries WHERE user_id IS NULL")
                .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void refusesAnEntryOutsideATransaction() {
        assertThatThrownBy(() -> auditTrail.record(entry())).isInstanceOf(IllegalTransactionStateException.class);

        assertThat(entries()).isZero();
    }

    @Test
    void keepsAnEntryOnlyWithTheChangeOfTheCaller() {
        transaction.executeWithoutResult(status -> {
            auditTrail.record(entry());
            status.setRollbackOnly();
        });
        assertThat(entries()).isZero();

        transaction.executeWithoutResult(status -> auditTrail.record(entry()));

        assertThat(jdbcClient.sql("SELECT array_to_string(changed_fields, ',') FROM flow.audit_entries")
                .query(String.class).single()).isEqualTo("dueDate,title");
    }

    @Test
    void createsNoAccountWhenItCannotBeAudited() {
        whileAuditFails(() -> assertThatThrownBy(() -> createAccount.create(email, "Test Person", PASSWORD))
                .isInstanceOf(RuntimeException.class));

        assertThat(jdbcClient.sql("SELECT count(*) FROM flow.users WHERE email = :email")
                .param("email", email).query(Long.class).single()).isZero();
    }

    @Test
    void leavesNoSessionWhenALoginCannotBeAudited() {
        createAccount.create(email, "Test Person", PASSWORD);
        long sessions = sessions();

        whileAuditFails(() -> assertThat(browser.logIn(email, PASSWORD).getStatus().value()).isEqualTo(500));

        assertThat(browser.cookies).doesNotContainKey(Browser.SESSION);
        assertThat(sessions()).isEqualTo(sessions);
        assertThat(browser.get("/session").getStatus().value()).isEqualTo(401);
    }

    private static AuditEntry entry() {
        return new AuditEntry(UUID.randomUUID(), ActorType.PERSON, Channel.WEB, "TASK_UPDATED", "TASK",
                UUID.randomUUID(), Outcome.SUCCESS, Set.of("title", "dueDate"));
    }

    private void whileAuditFails(Runnable action) {
        jdbcClient.sql("ALTER TABLE flow.audit_entries ADD CONSTRAINT refuse_all CHECK (false) NOT VALID").update();
        try {
            action.run();
        } finally {
            jdbcClient.sql("ALTER TABLE flow.audit_entries DROP CONSTRAINT refuse_all").update();
        }
    }

    private long entries() {
        return jdbcClient.sql("SELECT count(*) FROM flow.audit_entries").query(Long.class).single();
    }

    private long sessions() {
        return jdbcClient.sql("SELECT count(*) FROM flow.spring_session").query(Long.class).single();
    }
}
