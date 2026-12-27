package io.github.kaymevidal.flow.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.kaymevidal.flow.AuthenticatedClient;
import io.github.kaymevidal.flow.PostgresTestDatabase;
import io.github.kaymevidal.flow.identity.application.CreateAccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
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

/** The whole use of a task over real HTTP, and what it leaves in the audit trail. */
@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class TaskLifecycleIT {

    private static final String TITLE = "marker-title";
    private static final String DESCRIPTION = "marker-description";

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private CreateAccount createAccount;

    @Autowired
    private JdbcClient jdbcClient;

    private int port;
    private AuthenticatedClient person;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void logIn(@LocalServerPort int serverPort) {
        port = serverPort;
        person = AuthenticatedClient.logInNewUser(createAccount, port);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "none", value = {
            "LOW,none", "LOW,2030-05-17", "NORMAL,none", "NORMAL,2030-05-17", "HIGH,none", "HIGH,2030-05-17",
            "HIGH,2001-01-01"})
    void createsAndReadsBack(String priority, String dueDate) {
        String body = "{\"title\":\"  %s \",\"description\":\"%s\",\"priority\":\"%s\"%s}".formatted(TITLE,
                DESCRIPTION, priority, dueDate == null ? "" : ",\"dueDate\":\"" + dueDate + "\"");

        EntityExchangeResult<String> created = send(person.http(), HttpMethod.POST, "/tasks", body);

        assertStatus(created, 201);
        JsonNode task = json(created);
        String path = "/tasks/" + task.get("id").asString();
        assertThat(created.getResponseHeaders().getLocation()).hasToString(path);
        assertThat(task.get("title").asString()).isEqualTo(TITLE);
        assertThat(task.get("description").asString()).isEqualTo(DESCRIPTION);
        assertThat(task.get("priority").asString()).isEqualTo(priority);
        if (dueDate == null) {
            assertThat(task.get("dueDate").isNull()).isTrue();
        } else {
            assertThat(task.get("dueDate").asString()).isEqualTo(dueDate);
        }
        assertThat(task.get("status").asString()).isEqualTo("OPEN");
        assertThat(task.get("completedAt").isNull()).isTrue();
        assertThat(task.get("version").asLong()).isZero();
        assertThat(task.has("userId")).isFalse();
        // What is read equals what was answered, including the instants.
        assertThat(read(path)).isEqualTo(task);
        assertThat(json(send(person.http(), HttpMethod.GET, "/tasks", null)).get("items")).containsExactly(task);
    }

    @Test
    void goesThroughTheWholeLifeOfATask() {
        JsonNode created = create("{\"title\":\"%s\",\"dueDate\":\"2030-05-17\"}".formatted(TITLE));
        UUID id = UUID.fromString(created.get("id").asString());
        String path = "/tasks/" + id;
        assertThat(created.get("priority").asString()).isEqualTo("NORMAL");
        JsonNode second = create("{\"title\":\"second\",\"priority\":\"LOW\"}");

        // Newest first.
        JsonNode list = json(send(person.http(), HttpMethod.GET, "/tasks", null));
        assertThat(list.get("totalItems").asLong()).isEqualTo(2);
        assertThat(list.get("items")).containsExactly(second, created);

        String change = "{\"title\":\"%s changed\",\"description\":\"%s\",\"priority\":\"HIGH\","
                .formatted(TITLE, DESCRIPTION) + "\"dueDate\":\"2030-05-17\",\"version\":0}";
        EntityExchangeResult<String> edit = send(person.http(), HttpMethod.PUT, path, change);
        assertStatus(edit, 200);
        JsonNode edited = json(edit);
        assertThat(edited.get("version").asLong()).isEqualTo(1);
        assertThat(edited.get("createdAt")).isEqualTo(created.get("createdAt"));
        assertThat(instant(edited, "updatedAt")).isAfter(instant(created, "updatedAt"));
        assertThat(read(path)).isEqualTo(edited);

        // Sending what is already there changes nothing.
        EntityExchangeResult<String> same =
                send(person.http(), HttpMethod.PUT, path, change.replace("\"version\":0", "\"version\":1"));
        assertStatus(same, 200);
        assertThat(json(same)).isEqualTo(edited);

        // A replacement without description and due date removes them.
        EntityExchangeResult<String> clear = send(person.http(), HttpMethod.PUT, path,
                "{\"title\":\"%s changed\",\"priority\":\"HIGH\",\"version\":1}".formatted(TITLE));
        assertStatus(clear, 200);
        JsonNode cleared = json(clear);
        assertThat(cleared.get("dueDate").isNull()).isTrue();
        assertThat(cleared.get("description").isNull()).isTrue();
        assertThat(cleared.get("version").asLong()).isEqualTo(2);

        EntityExchangeResult<String> stale = send(person.http(), HttpMethod.PUT, path,
                "{\"title\":\"lost\",\"priority\":\"LOW\",\"version\":1}");
        assertStatus(stale, 409);
        assertThat(read(path)).isEqualTo(cleared);

        EntityExchangeResult<String> completion = send(person.http(), HttpMethod.POST, path + "/completion", null);
        assertStatus(completion, 200);
        JsonNode completed = json(completion);
        assertThat(completed.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(completed.get("completedAt").isNull()).isFalse();
        assertThat(completed.get("version").asLong()).isEqualTo(3);
        assertThat(completed.get("title")).isEqualTo(cleared.get("title"));

        EntityExchangeResult<String> again = send(person.http(), HttpMethod.POST, path + "/completion", null);
        assertStatus(again, 200);
        assertThat(json(again)).isEqualTo(completed);

        // Everything is still there in a new session, after the first one ended.
        assertStatus(send(person.http(), HttpMethod.DELETE, "/session", null), 204);
        assertStatus(send(person.http(), HttpMethod.GET, path, null), 401);
        RestTestClient later = logInAgain();
        assertThat(json(send(later, HttpMethod.GET, path, null))).isEqualTo(completed);
        assertThat(json(send(later, HttpMethod.GET, "/tasks", null)).get("items"))
                .containsExactly(second, completed);
        assertThat(json(send(later, HttpMethod.GET, "/tasks?status=COMPLETED", null)).get("items"))
                .containsExactly(completed);
        assertThat(json(send(later, HttpMethod.GET, "/tasks?status=OPEN", null)).get("items"))
                .containsExactly(second);

        // Neither the unchanged edit, the stale one nor the repeated completion left an entry.
        assertThat(auditOf(id))
                .extracting(row -> row.get("operation"), row -> row.get("user_id"), row -> row.get("target_type"),
                        row -> row.get("target_id"), row -> row.get("actor_type"), row -> row.get("channel"),
                        row -> row.get("outcome"), row -> row.get("fields"))
                .containsExactly(
                        entry("TASK_CREATED", id, ""),
                        entry("TASK_UPDATED", id, "description,priority,title"),
                        entry("TASK_UPDATED", id, "description,dueDate"),
                        entry("TASK_COMPLETED", id, ""));
        assertThat(jdbcClient.sql("SELECT a::text FROM flow.audit_entries a WHERE user_id = :id")
                .param("id", person.userId()).query(String.class).list())
                .isNotEmpty()
                .noneMatch(row -> row.contains("marker-") || row.contains("second") || row.contains("2030-05-17"));
    }

    @Test
    void undoesACreationThatCannotBeAudited() {
        whileAuditFails(() -> assertHiddenFailure(
                send(person.http(), HttpMethod.POST, "/tasks", "{\"title\":\"%s\"}".formatted(TITLE))));

        assertThat(rows()).isEmpty();
    }

    @Test
    void undoesAnEditAndACompletionThatCannotBeAudited() {
        String path = "/tasks/" + create("{\"title\":\"%s\"}".formatted(TITLE)).get("id").asString();
        List<String> before = rows();

        whileAuditFails(() -> {
            assertHiddenFailure(send(person.http(), HttpMethod.PUT, path,
                    "{\"title\":\"other\",\"priority\":\"HIGH\",\"version\":0}"));
            assertHiddenFailure(send(person.http(), HttpMethod.POST, path + "/completion", null));
        });

        assertThat(rows()).isEqualTo(before);
        // Nothing was left half done: the same version can still be completed.
        assertStatus(send(person.http(), HttpMethod.POST, path + "/completion", null), 200);
    }

    @Test
    void reopensACompletedTaskAndCompletesItAgain() {
        JsonNode created = create("{\"title\":\"%s\",\"description\":\"%s\"}".formatted(TITLE, DESCRIPTION));
        UUID id = UUID.fromString(created.get("id").asString());
        String path = "/tasks/" + id;
        EntityExchangeResult<String> completion = send(person.http(), HttpMethod.POST, path + "/completion", null);
        assertStatus(completion, 200);
        JsonNode completed = json(completion);

        EntityExchangeResult<String> reopening = send(person.http(), HttpMethod.DELETE, path + "/completion", null);

        assertStatus(reopening, 200);
        JsonNode reopened = json(reopening);
        assertThat(reopened.get("status").asString()).isEqualTo("OPEN");
        assertThat(reopened.get("completedAt").isNull()).isTrue();
        assertThat(reopened.get("version").asLong()).isEqualTo(2);
        assertThat(reopened.get("title")).isEqualTo(created.get("title"));
        assertThat(reopened.get("description")).isEqualTo(created.get("description"));
        assertThat(reopened.get("createdAt")).isEqualTo(created.get("createdAt"));
        assertThat(instant(reopened, "updatedAt")).isAfter(instant(completed, "updatedAt"));
        assertThat(read(path)).isEqualTo(reopened);
        JsonNode open = json(send(person.http(), HttpMethod.GET, "/tasks?status=OPEN", null));
        assertThat(open.get("totalItems").asLong()).isEqualTo(1);
        assertThat(open.get("items")).containsExactly(reopened);
        JsonNode done = json(send(person.http(), HttpMethod.GET, "/tasks?status=COMPLETED", null));
        assertThat(done.get("totalItems").asLong()).isZero();
        assertThat(done.get("items")).isEmpty();

        EntityExchangeResult<String> again = send(person.http(), HttpMethod.DELETE, path + "/completion", null);
        assertStatus(again, 200);
        assertThat(json(again)).isEqualTo(reopened);
        assertStatus(send(person.http(), HttpMethod.PUT, path,
                "{\"title\":\"lost\",\"priority\":\"LOW\",\"version\":1}"), 409);

        JsonNode recompleted = json(send(person.http(), HttpMethod.POST, path + "/completion", null));
        assertThat(instant(recompleted, "completedAt")).isAfter(instant(completed, "completedAt"));
        assertThat(recompleted.get("version").asLong()).isEqualTo(3);
        assertThat(json(send(person.http(), HttpMethod.GET, "/tasks?status=COMPLETED", null)).get("items"))
                .containsExactly(recompleted);

        assertThat(auditOf(id))
                .extracting(row -> row.get("operation"), row -> row.get("user_id"), row -> row.get("target_type"),
                        row -> row.get("target_id"), row -> row.get("actor_type"), row -> row.get("channel"),
                        row -> row.get("outcome"), row -> row.get("fields"))
                .containsExactly(
                        entry("TASK_CREATED", id, ""),
                        entry("TASK_COMPLETED", id, ""),
                        entry("TASK_REOPENED", id, ""),
                        entry("TASK_COMPLETED", id, ""));
    }

    @Test
    void undoesAReopeningThatCannotBeAudited() {
        String path = "/tasks/" + create("{\"title\":\"%s\"}".formatted(TITLE)).get("id").asString();
        assertStatus(send(person.http(), HttpMethod.POST, path + "/completion", null), 200);
        List<String> before = rows();

        whileAuditFails(() -> assertHiddenFailure(
                send(person.http(), HttpMethod.DELETE, path + "/completion", null)));

        assertThat(rows()).isEqualTo(before);
        assertStatus(send(person.http(), HttpMethod.DELETE, path + "/completion", null), 200);
    }

    private org.assertj.core.groups.Tuple entry(String operation, UUID target, String changedFields) {
        return tuple(operation, person.userId(), "TASK", target, "PERSON", "WEB", "SUCCESS", changedFields);
    }

    private List<Map<String, Object>> auditOf(UUID task) {
        return jdbcClient.sql("""
                        SELECT operation, user_id, target_type, target_id, actor_type, channel, outcome,
                            array_to_string(ARRAY(SELECT unnest(changed_fields) ORDER BY 1), ',') AS fields
                        FROM flow.audit_entries WHERE target_id = :id ORDER BY occurred_at""")
                .param("id", task)
                .query()
                .listOfRows();
    }

    private void whileAuditFails(Runnable action) {
        jdbcClient.sql("ALTER TABLE flow.audit_entries ADD CONSTRAINT refuse_all CHECK (false) NOT VALID").update();
        try {
            action.run();
        } finally {
            jdbcClient.sql("ALTER TABLE flow.audit_entries DROP CONSTRAINT refuse_all").update();
        }
    }

    private static void assertHiddenFailure(EntityExchangeResult<String> result) {
        assertStatus(result, 500);
        assertThat(result.getResponseBody())
                .doesNotContain("Exception", "refuse_all", "audit_entries", "org.springframework", TITLE);
    }

    /** Logs the same person in once more, as a browser with no cookies would. */
    private RestTestClient logInAgain() {
        RestTestClient anonymous = RestTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        String token = cookie(anonymous.get().uri("/session").exchange().expectBody(String.class).returnResult(),
                "XSRF-TOKEN");
        EntityExchangeResult<String> login = anonymous.post().uri("/session")
                .header(HttpHeaders.COOKIE, "XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"email\":\"%s\",\"password\":\"%s\"}"
                        .formatted(person.email(), AuthenticatedClient.PASSWORD))
                .exchange().expectBody(String.class).returnResult();
        assertStatus(login, 204);
        return anonymous.mutate()
                .defaultHeader(HttpHeaders.COOKIE, "SESSION=" + cookie(login, "SESSION"))
                .build();
    }

    private static String cookie(EntityExchangeResult<String> result, String name) {
        List<ResponseCookie> cookies = new ArrayList<>(result.getResponseCookies().get(name));
        return cookies.getLast().getValue();
    }

    private JsonNode create(String body) {
        EntityExchangeResult<String> result = send(person.http(), HttpMethod.POST, "/tasks", body);
        assertStatus(result, 201);
        return json(result);
    }

    private JsonNode read(String path) {
        EntityExchangeResult<String> result = send(person.http(), HttpMethod.GET, path, null);
        assertStatus(result, 200);
        return json(result);
    }

    private List<String> rows() {
        return jdbcClient.sql("SELECT t::text FROM flow.tasks t WHERE user_id = :id ORDER BY id")
                .param("id", person.userId())
                .query(String.class)
                .list();
    }

    private static EntityExchangeResult<String> send(RestTestClient client, HttpMethod method, String path,
            String body) {
        RestTestClient.RequestBodySpec request = client.method(method).uri(path);
        RestTestClient.RequestHeadersSpec<?> ready = body == null ? request
                : request.contentType(MediaType.APPLICATION_JSON).body(body);
        return ready.exchange().expectBody(String.class).returnResult();
    }

    private static Instant instant(JsonNode task, String field) {
        return Instant.parse(task.get(field).asString());
    }

    private static JsonNode json(EntityExchangeResult<String> result) {
        return JSON.readTree(result.getResponseBody());
    }

    private static void assertStatus(EntityExchangeResult<String> result, int status) {
        assertThat(result.getStatus().value()).isEqualTo(status);
    }
}
