package io.github.kaymevidal.flow.tasks;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.kaymevidal.flow.AuthenticatedClient;
import io.github.kaymevidal.flow.PostgresTestDatabase;
import io.github.kaymevidal.flow.identity.application.CreateAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The negative tests required by docs/SECURITY.md, with two people, over real HTTP and PostgreSQL. */
@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class TaskIsolationIT {

    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private CreateAccount createAccount;

    @Autowired
    private JdbcClient jdbcClient;

    private int port;
    private AuthenticatedClient owner;
    private AuthenticatedClient other;
    /** An open task of {@code owner}. */
    private UUID task;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void createTwoPeople(@LocalServerPort int serverPort) {
        port = serverPort;
        owner = AuthenticatedClient.logInNewUser(createAccount, port);
        other = AuthenticatedClient.logInNewUser(createAccount, port);
        task = create(owner, "owner secret title");
    }

    @ParameterizedTest
    @CsvSource({"GET,/tasks", "GET,/tasks/{id}", "POST,/tasks", "PUT,/tasks/{id}", "POST,/tasks/{id}/completion"})
    void answers401WithoutASession(String method, String path) {
        RestTestClient anonymous = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        // A visitor gets a CSRF token like the interface does, so that only the missing session can refuse.
        String token = anonymous.get().uri("/session").exchange().expectBody(String.class).returnResult()
                .getResponseCookies().getFirst(CSRF_COOKIE).getValue();
        List<String> before = rows();

        EntityExchangeResult<String> result = send(anonymous.mutate()
                .defaultHeader(HttpHeaders.COOKIE, CSRF_COOKIE + "=" + token)
                .defaultHeader(CSRF_HEADER, token)
                .build(), method, path);

        assertUnauthorized(result);
        assertThat(rows()).isEqualTo(before);
    }

    @ParameterizedTest
    @CsvSource({"GET,/tasks", "GET,/tasks/{id}", "POST,/tasks", "PUT,/tasks/{id}", "POST,/tasks/{id}/completion"})
    void answers401AfterTheSessionWasEnded(String method, String path) {
        assertThat(owner.http().delete().uri("/session").exchange().expectBody(String.class).returnResult()
                .getStatus().value()).isEqualTo(204);
        List<String> before = rows();

        assertUnauthorized(send(owner.http(), method, path));
        assertThat(rows()).isEqualTo(before);
    }

    @ParameterizedTest
    @CsvSource({"GET,/tasks", "GET,/tasks/{id}", "POST,/tasks", "PUT,/tasks/{id}", "POST,/tasks/{id}/completion"})
    void answers401AfterTheSessionExpired(String method, String path) {
        assertThat(send(owner.http(), "GET", "/tasks/{id}").getStatus().value()).isEqualTo(200);
        // Inactivity is measured with the system clock, so the stored instants are moved into the past.
        assertThat(jdbcClient.sql("""
                        UPDATE flow.spring_session
                        SET last_access_time = last_access_time - :idle, expiry_time = expiry_time - :idle
                        WHERE principal_name = :name""")
                .param("idle", Duration.ofHours(9).toMillis())
                .param("name", owner.userId().toString())
                .update()).isEqualTo(1);
        List<String> before = rows();

        assertUnauthorized(send(owner.http(), method, path));
        assertThat(rows()).isEqualTo(before);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            GET  | /tasks/{id}            |
            PUT  | /tasks/{id}            | {"title":"taken","priority":"LOW","version":0}
            PUT  | /tasks/{id}            | {"title":"taken","priority":"LOW","version":41}
            PUT  | /tasks/{id}            | {"title":"owner secret title","priority":"NORMAL","version":0}
            POST | /tasks/{id}/completion |
            DELETE | /tasks/{id}/completion |
            """)
    void answersForSomeoneElsesTaskExactlyAsForAMissingOne(String method, String path, String body) {
        assertHiddenFromOther(method, path, body, task);
    }

    /** A completed task takes another path: completing it again succeeds for its owner. */
    @Test
    void hidesACompletedTaskOfSomeoneElse() {
        assertThat(send(owner.http(), "POST", "/tasks/{id}/completion").getStatus().value()).isEqualTo(200);

        assertHiddenFromOther("POST", "/tasks/{id}/completion", null, task);
        assertHiddenFromOther("DELETE", "/tasks/{id}/completion", null, task);
        assertHiddenFromOther("GET", "/tasks/{id}", null, task);
    }

    @Test
    void showsNothingOfSomeoneElseInListsAndTotals() {
        // Different numbers of open and completed tasks, so that a mixed total cannot match by chance.
        List<UUID> ownerOpen = new ArrayList<>(List.of(task));
        ownerOpen.add(create(owner, "owner second"));
        UUID ownerDone = create(owner, "owner done");
        complete(owner, ownerDone);
        List<UUID> otherOpen = List.of(create(other, "other open"));
        List<UUID> otherDone = List.of(create(other, "other done 1"), create(other, "other done 2"),
                create(other, "other done 3"));
        otherDone.forEach(id -> complete(other, id));

        List<UUID> ownerAll = new ArrayList<>(ownerOpen);
        ownerAll.add(ownerDone);
        List<UUID> otherAll = new ArrayList<>(otherOpen);
        otherAll.addAll(otherDone);

        assertPages(owner, "", ownerAll);
        assertPages(owner, "status=OPEN", ownerOpen);
        assertPages(owner, "status=COMPLETED", List.of(ownerDone));
        assertPages(other, "", otherAll);
        assertPages(other, "status=OPEN", otherOpen);
        assertPages(other, "status=COMPLETED", otherDone);
        // A parameter naming someone else changes nothing.
        assertPages(other, "userId=" + owner.userId() + "&user_id=" + owner.userId(), otherAll);
    }

    @ParameterizedTest
    @ValueSource(strings = {"userId", "user_id", "ownerId"})
    void refusesAnOwnerInTheBody(String property) {
        List<String> before = rows();
        String foreign = "\"%s\":\"%s\"".formatted(property, owner.userId());

        for (AuthenticatedClient client : List.of(owner, other)) {
            assertThat(send(client.http(), HttpMethod.POST, "/tasks", "{\"title\":\"a\"," + foreign + "}")
                    .getStatus().value()).isEqualTo(400);
            assertThat(send(client.http(), HttpMethod.PUT, "/tasks/" + task,
                    "{\"title\":\"a\",\"priority\":\"LOW\",\"version\":0," + foreign + "}")
                    .getStatus().value()).isEqualTo(400);
        }

        assertThat(rows()).isEqualTo(before);
    }

    /** Completion takes no body: one naming an owner must not let anyone act on another person's task. */
    @Test
    void anOwnerInTheBodyOfACompletionReachesNoOneElsesTask() {
        List<String> before = rows();

        EntityExchangeResult<String> result = send(other.http(), HttpMethod.POST, "/tasks/" + task + "/completion",
                "{\"userId\":\"%s\"}".formatted(owner.userId()));

        assertThat(result.getStatus().value()).isIn(400, 404);
        assertThat(rows()).isEqualTo(before);
    }

    @ParameterizedTest
    @CsvSource({"POST,/tasks", "PUT,/tasks/{id}", "POST,/tasks/{id}/completion"})
    void refusesAChangeWithoutTheRightCsrfToken(String method, String path) {
        List<String> before = rows();
        RestTestClient missing = owner.http().mutate()
                .defaultHeaders(headers -> headers.remove(CSRF_HEADER))
                .build();

        assertForbidden(send(missing, method, path));
        for (String wrong : List.of("", UUID.randomUUID().toString())) {
            RestTestClient forged = owner.http().mutate()
                    .defaultHeaders(headers -> headers.set(CSRF_HEADER, wrong))
                    .build();
            assertForbidden(send(forged, method, path));
        }
        assertThat(rows()).isEqualTo(before);

        // The same request with the token is accepted, so the refusals above were about the token.
        assertThat(send(owner.http(), method, path).getStatus().is2xxSuccessful()).isTrue();
        assertThat(rows()).isNotEqualTo(before);
    }

    /** The task is completed first: reopening an open one would change nothing even if it were allowed. */
    @Test
    void refusesToReopenWithoutASession() {
        complete(owner, task);
        RestTestClient anonymous = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        String token = anonymous.get().uri("/session").exchange().expectBody(String.class).returnResult()
                .getResponseCookies().getFirst(CSRF_COOKIE).getValue();
        List<String> before = rows();
        List<String> audit = auditRows();

        assertUnauthorized(send(anonymous.mutate()
                .defaultHeader(HttpHeaders.COOKIE, CSRF_COOKIE + "=" + token)
                .defaultHeader(CSRF_HEADER, token)
                .build(), "DELETE", "/tasks/{id}/completion"));

        assertThat(rows()).isEqualTo(before);
        assertThat(auditRows()).isEqualTo(audit);
    }

    @Test
    void refusesToReopenWithoutTheRightCsrfToken() {
        complete(owner, task);
        List<String> before = rows();
        List<String> audit = auditRows();
        RestTestClient missing = owner.http().mutate()
                .defaultHeaders(headers -> headers.remove(CSRF_HEADER))
                .build();

        assertForbidden(send(missing, "DELETE", "/tasks/{id}/completion"));
        for (String wrong : List.of("", UUID.randomUUID().toString())) {
            RestTestClient forged = owner.http().mutate()
                    .defaultHeaders(headers -> headers.set(CSRF_HEADER, wrong))
                    .build();
            assertForbidden(send(forged, "DELETE", "/tasks/{id}/completion"));
        }
        assertThat(rows()).isEqualTo(before);
        assertThat(auditRows()).isEqualTo(audit);

        assertThat(send(owner.http(), "DELETE", "/tasks/{id}/completion").getStatus().value()).isEqualTo(200);
        assertThat(rows()).isNotEqualTo(before);
    }

    private void assertHiddenFromOther(String method, String path, String body, UUID foreign) {
        List<String> before = rows();
        List<String> audit = auditRows();
        UUID missing = UUID.randomUUID();

        EntityExchangeResult<String> theirs =
                send(other.http(), HttpMethod.valueOf(method), path.replace("{id}", foreign.toString()), body);
        EntityExchangeResult<String> none =
                send(other.http(), HttpMethod.valueOf(method), path.replace("{id}", missing.toString()), body);

        assertThat(theirs.getStatus().value()).isEqualTo(404);
        assertThat(none.getStatus().value()).isEqualTo(404);
        // A problem may echo the requested path; apart from that identifier, the two bodies must not differ at all.
        assertThat(theirs.getResponseBody().replace(foreign.toString(), "{id}"))
                .isEqualTo(none.getResponseBody().replace(missing.toString(), "{id}"))
                .doesNotContain("secret", owner.userId().toString());
        assertThat(theirs.getResponseHeaders().getContentType())
                .isEqualTo(none.getResponseHeaders().getContentType());
        assertThat(rows()).isEqualTo(before);
        assertThat(auditRows()).isEqualTo(audit);
    }

    /** Walks every page at several sizes, and one past the end. */
    private void assertPages(AuthenticatedClient client, String query, List<UUID> expected) {
        for (int size : new int[] {1, 2, 100}) {
            List<UUID> seen = new ArrayList<>();
            int pages = (expected.size() + size - 1) / size;
            for (int page = 0; page <= pages; page++) {
                JsonNode body = json(send(client.http(), HttpMethod.GET,
                        "/tasks?page=%d&size=%d&%s".formatted(page, size, query), null));
                assertThat(body.get("totalItems").asLong()).as(query).isEqualTo(expected.size());
                body.get("items").forEach(item -> seen.add(UUID.fromString(item.get("id").asString())));
            }
            assertThat(seen).as("%s size %d", query, size).containsExactlyInAnyOrderElementsOf(expected);
        }
    }

    /** A valid request of each kind against the task of {@code owner}. */
    private EntityExchangeResult<String> send(RestTestClient client, String method, String path) {
        String body = null;
        if (method.equals("PUT")) {
            body = "{\"title\":\"changed\",\"priority\":\"HIGH\",\"version\":0}";
        } else if (method.equals("POST") && path.equals("/tasks")) {
            body = "{\"title\":\"new\"}";
        }
        return send(client, HttpMethod.valueOf(method), path.replace("{id}", task.toString()), body);
    }

    private static EntityExchangeResult<String> send(RestTestClient client, HttpMethod method, String path,
            String body) {
        RestTestClient.RequestBodySpec request = client.method(method).uri(path);
        RestTestClient.RequestHeadersSpec<?> ready = body == null ? request
                : request.contentType(MediaType.APPLICATION_JSON).body(body);
        return ready.exchange().expectBody(String.class).returnResult();
    }

    private UUID create(AuthenticatedClient client, String title) {
        EntityExchangeResult<String> result =
                send(client.http(), HttpMethod.POST, "/tasks", "{\"title\":\"%s\"}".formatted(title));
        assertThat(result.getStatus().value()).isEqualTo(201);
        return UUID.fromString(json(result).get("id").asString());
    }

    private void complete(AuthenticatedClient client, UUID id) {
        assertThat(send(client.http(), HttpMethod.POST, "/tasks/" + id + "/completion", null).getStatus().value())
                .isEqualTo(200);
    }

    private static JsonNode json(EntityExchangeResult<String> result) {
        return JSON.readTree(result.getResponseBody());
    }

    private static void assertUnauthorized(EntityExchangeResult<String> result) {
        assertThat(result.getStatus().value()).isEqualTo(401);
        assertThat(result.getResponseBody()).doesNotContain("secret");
    }

    private static void assertForbidden(EntityExchangeResult<String> result) {
        assertThat(result.getStatus().value()).isEqualTo(403);
    }

    /** Every column of every task of the two people. */
    private List<String> rows() {
        return jdbcClient.sql("SELECT t::text FROM flow.tasks t WHERE user_id IN (:ids) ORDER BY id")
                .param("ids", List.of(owner.userId(), other.userId()))
                .query(String.class)
                .list();
    }

    private List<String> auditRows() {
        return jdbcClient.sql("SELECT a::text FROM flow.audit_entries a WHERE target_type = 'TASK' ORDER BY id")
                .query(String.class)
                .list();
    }
}
