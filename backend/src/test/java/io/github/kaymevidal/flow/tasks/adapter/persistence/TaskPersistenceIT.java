package io.github.kaymevidal.flow.tasks.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.kaymevidal.flow.PostgresTestDatabase;
import io.github.kaymevidal.flow.audit.AuditEntry;
import io.github.kaymevidal.flow.audit.AuditTrail;
import io.github.kaymevidal.flow.identity.CurrentUser;
import io.github.kaymevidal.flow.tasks.application.TaskNotFoundException;
import io.github.kaymevidal.flow.tasks.application.TaskRepository;
import io.github.kaymevidal.flow.tasks.application.TaskService;
import io.github.kaymevidal.flow.tasks.application.TaskVersionConflictException;
import io.github.kaymevidal.flow.tasks.domain.Priority;
import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskContent;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

/** The task use cases against a real PostgreSQL. Only identity and audit are replaced. */
@Testcontainers
@SpringBootTest
class TaskPersistenceIT {

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private TaskService service;

    @Autowired
    private JdbcClient jdbcClient;

    @MockitoSpyBean
    private TaskRepository repository;

    @MockitoBean
    private AuditTrail auditTrail;

    @MockitoBean
    private CurrentUser currentUser;

    private UUID alice;
    private UUID bob;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void createTwoUsers() {
        jdbcClient.sql("DELETE FROM flow.tasks").update();
        alice = insertUser();
        bob = insertUser();
    }

    @Test
    void storesAndReadsBackEveryField() {
        TaskContent content = new TaskContent("\uD83D\uDE00".repeat(200), "\uD83D\uDE00".repeat(10_000),
                Priority.HIGH, LocalDate.of(1, 1, 1));

        Task created = service.create(alice, content);

        assertThat(service.get(alice, created.id())).isEqualTo(created);
        TaskContent plain = new TaskContent("plain", null, null, LocalDate.of(9999, 12, 31));
        Task edited = service.edit(alice, created.id(), 0, plain);
        assertThat(service.get(alice, created.id())).isEqualTo(edited);
        Task completed = service.complete(alice, created.id());
        assertThat(service.get(alice, created.id())).isEqualTo(completed);
        assertThat(completed.content()).isEqualTo(plain);
        assertThat(completed.version()).isEqualTo(2);
        assertThat(service.complete(alice, created.id())).isEqualTo(completed);
    }

    @Test
    void listsAndCountsOnlyTheOwnersTasks() {
        Task open = service.create(alice, titled("open"));
        Task done = service.complete(alice, service.create(alice, titled("done")).id());
        service.create(bob, titled("other"));
        service.complete(bob, service.create(bob, titled("other done")).id());

        assertThat(service.list(alice, null, 0, 20).items()).containsExactly(done, open);
        assertThat(service.list(alice, null, 0, 20).totalItems()).isEqualTo(2);
        assertThat(service.list(alice, TaskStatus.OPEN, 0, 20).items()).containsExactly(open);
        assertThat(service.list(alice, TaskStatus.OPEN, 0, 20).totalItems()).isEqualTo(1);
        assertThat(service.list(alice, TaskStatus.COMPLETED, 0, 20).items()).containsExactly(done);
        assertThat(service.list(alice, TaskStatus.COMPLETED, 0, 20).totalItems()).isEqualTo(1);
    }

    @Test
    void pagesNewestFirstAndBreaksTiesById() {
        Instant instant = Instant.parse("2026-01-01T00:00:00Z");
        List<UUID> ids = List.of(UUID.fromString("00000000-0000-0000-0000-000000000001"),
                UUID.fromString("00000000-0000-0000-0000-000000000002"),
                UUID.fromString("00000000-0000-0000-0000-000000000003"));
        repository.insert(Task.create(ids.get(1), alice, titled("b"), instant));
        repository.insert(Task.create(ids.get(2), alice, titled("c"), instant));
        repository.insert(Task.create(ids.get(0), alice, titled("a"), instant));
        Task newest = service.create(alice, titled("newest"));

        assertThat(service.list(alice, null, 0, 2).items()).extracting(Task::id)
                .containsExactly(newest.id(), ids.get(0));
        assertThat(service.list(alice, null, 1, 2).items()).extracting(Task::id)
                .containsExactly(ids.get(1), ids.get(2));
        assertThat(service.list(alice, null, 2, 2).items()).isEmpty();
    }

    @Test
    void treatsAnotherUsersTaskAsMissingAndLeavesItUntouched() {
        Task task = service.create(alice, titled("private"));
        Map<String, Object> before = row(task.id());
        org.mockito.Mockito.clearInvocations(auditTrail);

        assertThatThrownBy(() -> service.get(bob, task.id())).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> service.edit(bob, task.id(), 0, titled("stolen")))
                .isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> service.complete(bob, task.id())).isInstanceOf(TaskNotFoundException.class);

        // The statements themselves are restricted to the owner, not only the lookup before them.
        Task forged = new Task(task.id(), bob, titled("stolen"), null, task.createdAt(), task.updatedAt(), 1);
        assertThat(repository.update(forged, 0)).isFalse();
        assertThat(repository.markCompleted(forged.complete(Instant.now()))).isEmpty();

        assertThat(row(task.id())).isEqualTo(before);
        verifyNoInteractions(auditTrail);
    }

    @Test
    void detectsAStaleVersionInTheUpdateItself() {
        Task task = service.create(alice, titled("original"));
        Task first = task.edit(titled("first"), Instant.now());

        assertThat(repository.update(first, 0)).isTrue();
        assertThat(repository.update(task.edit(titled("second"), Instant.now()), 0)).isFalse();
        assertThat(row(task.id())).containsEntry("title", "first").containsEntry("version", 1L);
    }

    @Test
    void letsOnlyOneOfTwoConcurrentEditsWin() throws Exception {
        Task task = service.create(alice, titled("original"));
        org.mockito.Mockito.clearInvocations(auditTrail);
        makeTheFirstTwoReadsMeet();

        List<Object> results = concurrently(
                () -> service.edit(alice, task.id(), 0, titled("one")),
                () -> service.edit(alice, task.id(), 0, titled("two")));

        assertThat(results).filteredOn(TaskVersionConflictException.class::isInstance).hasSize(1);
        Task winner = (Task) results.stream().filter(Task.class::isInstance).findFirst().orElseThrow();
        assertThat(row(task.id())).containsEntry("title", winner.content().title()).containsEntry("version", 1L);
        verify(auditTrail).record(any());
    }

    @Test
    void completesOnceWhenTwoRequestsArriveTogether() throws Exception {
        Task task = service.create(alice, titled("original"));
        org.mockito.Mockito.clearInvocations(auditTrail);
        makeTheFirstTwoReadsMeet();

        List<Object> results = concurrently(
                () -> service.complete(alice, task.id()),
                () -> service.complete(alice, task.id()));

        assertThat(results.get(0)).isInstanceOf(Task.class).isEqualTo(results.get(1));
        assertThat(row(task.id())).containsEntry("version", 1L);
        verify(auditTrail).record(any());
    }

    @Test
    void losesNeitherChangeWhenAnEditAndACompletionArriveTogether() throws Exception {
        Task task = service.create(alice, titled("original"));
        makeTheFirstTwoReadsMeet();

        List<Object> results = concurrently(
                () -> service.edit(alice, task.id(), 0, titled("edited")),
                () -> service.complete(alice, task.id()));

        Task stored = service.get(alice, task.id());
        assertThat(stored.status()).isEqualTo(TaskStatus.COMPLETED);
        // Either the edit came first and both apply, or the completion came first and the edit is told so.
        if (results.get(0) instanceof TaskVersionConflictException) {
            assertThat(stored.content().title()).isEqualTo("original");
            assertThat(stored.version()).isEqualTo(1);
        } else {
            assertThat(stored.content().title()).isEqualTo("edited");
            assertThat(stored.version()).isEqualTo(2);
        }
    }

    @Test
    void recordsInsideTheTransactionOfTheChange() {
        List<Boolean> insideTransaction = new ArrayList<>();
        doAnswer(invocation -> insideTransaction.add(TransactionSynchronizationManager.isActualTransactionActive()))
                .when(auditTrail).record(any());

        Task task = service.create(alice, titled("a"));
        service.edit(alice, task.id(), 0, titled("b"));
        service.complete(alice, task.id());

        assertThat(insideTransaction).containsExactly(true, true, true);
        ArgumentCaptor<AuditEntry> entries = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditTrail, org.mockito.Mockito.times(3)).record(entries.capture());
        assertThat(entries.getAllValues()).extracting(AuditEntry::operation)
                .containsExactly("TASK_CREATED", "TASK_UPDATED", "TASK_COMPLETED");
        assertThat(entries.getAllValues().get(1).changedFields()).isEqualTo(Set.of("title"));
    }

    @Test
    void undoesEveryChangeThatCannotBeAudited() {
        Task task = service.create(alice, titled("original"));
        Map<String, Object> before = row(task.id());
        doThrow(new IllegalStateException("audit unavailable")).when(auditTrail).record(any());

        assertThatThrownBy(() -> service.create(alice, titled("new"))).hasMessage("audit unavailable");
        assertThatThrownBy(() -> service.edit(alice, task.id(), 0, titled("changed")))
                .hasMessage("audit unavailable");
        assertThatThrownBy(() -> service.complete(alice, task.id())).hasMessage("audit unavailable");

        assertThat(row(task.id())).isEqualTo(before);
        assertThat(service.list(alice, null, 0, 20).totalItems()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
        "title,       '   ',  tasks_title_length",
        "title,       LONG,   tasks_title_length",
        "description, LONG,   tasks_description_length",
        "priority,    URGENT, tasks_priority_known",
        "user_id,     NOBODY, tasks_user_fk"})
    void isProtectedByDatabaseConstraints(String column, String value, String constraint) {
        Task task = service.create(alice, titled("a"));
        Object invalid = switch (value) {
            case "LONG" -> "a".repeat("title".equals(column) ? 201 : 10_001);
            case "NOBODY" -> UUID.randomUUID();
            default -> value;
        };

        assertThatThrownBy(() -> jdbcClient.sql("UPDATE flow.tasks SET " + column + " = :value WHERE id = :id")
                .param("value", invalid).param("id", task.id()).update())
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @Test
    void reopensWithoutTouchingTheContentAndRefusesTheOldVersion() {
        TaskContent content = new TaskContent("title", "description", Priority.HIGH, LocalDate.of(2030, 1, 2));
        Task completed = service.complete(alice, service.create(alice, content).id());

        Task reopened = service.reopen(alice, completed.id());

        assertThat(reopened.status()).isEqualTo(TaskStatus.OPEN);
        assertThat(reopened.content()).isEqualTo(content);
        assertThat(reopened.createdAt()).isEqualTo(completed.createdAt());
        assertThat(reopened.updatedAt()).isAfter(completed.updatedAt());
        assertThat(reopened.version()).isEqualTo(2);
        assertThat(service.get(alice, completed.id())).isEqualTo(reopened);
        assertThat(service.list(alice, TaskStatus.OPEN, 0, 20).items()).containsExactly(reopened);
        assertThat(service.list(alice, TaskStatus.COMPLETED, 0, 20).totalItems()).isZero();
        assertThat(service.reopen(alice, completed.id())).isEqualTo(reopened);
        assertThatThrownBy(() -> service.edit(alice, completed.id(), completed.version(), titled("late")))
                .isInstanceOf(TaskVersionConflictException.class);
        assertThat(service.get(alice, completed.id())).isEqualTo(reopened);
    }

    @Test
    void reopensNothingOfAnotherUser() {
        Task task = service.complete(alice, service.create(alice, titled("private")).id());
        Map<String, Object> before = row(task.id());
        org.mockito.Mockito.clearInvocations(auditTrail);

        assertThatThrownBy(() -> service.reopen(bob, task.id())).isInstanceOf(TaskNotFoundException.class);

        // The statement itself is restricted to the owner, not only the lookup before it.
        Task forged = new Task(task.id(), bob, task.content(), task.completedAt(), task.createdAt(),
                task.updatedAt(), task.version());
        assertThat(repository.markReopened(forged.reopen(Instant.now()))).isEmpty();

        assertThat(row(task.id())).isEqualTo(before);
        verifyNoInteractions(auditTrail);
    }

    @Test
    void reopensOnceWhenTwoRequestsArriveTogether() throws Exception {
        Task task = service.complete(alice, service.create(alice, titled("original")).id());
        org.mockito.Mockito.clearInvocations(auditTrail);
        makeTheFirstTwoReadsMeet();

        List<Object> results = concurrently(
                () -> service.reopen(alice, task.id()),
                () -> service.reopen(alice, task.id()));

        assertThat(results.get(0)).isInstanceOf(Task.class).isEqualTo(results.get(1));
        assertThat(row(task.id())).containsEntry("completed_at", null).containsEntry("version", 2L);
        verify(auditTrail).record(any());
    }

    @Test
    void losesNeitherChangeWhenAnEditAndAReopeningArriveTogether() throws Exception {
        Task task = service.complete(alice, service.create(alice, titled("original")).id());
        makeTheFirstTwoReadsMeet();

        List<Object> results = concurrently(
                () -> service.edit(alice, task.id(), 1, titled("edited")),
                () -> service.reopen(alice, task.id()));

        Task stored = service.get(alice, task.id());
        assertThat(stored.status()).isEqualTo(TaskStatus.OPEN);
        // Either the edit came first and both apply, or the reopening came first and the edit is told so.
        if (results.get(0) instanceof TaskVersionConflictException) {
            assertThat(stored.content().title()).isEqualTo("original");
            assertThat(stored.version()).isEqualTo(2);
        } else {
            assertThat(stored.content().title()).isEqualTo("edited");
            assertThat(stored.version()).isEqualTo(3);
        }
    }

    @Test
    void auditsAReopeningInsideItsTransactionAndUndoesItWhenThatFails() {
        Task task = service.complete(alice, service.create(alice, titled("original")).id());
        Map<String, Object> before = row(task.id());
        List<Boolean> insideTransaction = new ArrayList<>();
        doAnswer(invocation -> {
            insideTransaction.add(TransactionSynchronizationManager.isActualTransactionActive());
            throw new IllegalStateException("audit unavailable");
        }).when(auditTrail).record(any());

        assertThatThrownBy(() -> service.reopen(alice, task.id())).hasMessage("audit unavailable");

        assertThat(insideTransaction).containsExactly(true);
        assertThat(row(task.id())).isEqualTo(before);
    }

    /** Both requests read the same state before either writes, without depending on timing. */
    private void makeTheFirstTwoReadsMeet() {
        CyclicBarrier bothHaveRead = new CyclicBarrier(2);
        AtomicInteger reads = new AtomicInteger();
        doAnswer(invocation -> {
            Object found = invocation.callRealMethod();
            if (reads.incrementAndGet() <= 2) {
                bothHaveRead.await(10, TimeUnit.SECONDS);
            }
            return found;
        }).when(repository).find(any(), any());
    }

    /** Each result is the returned task or the exception thrown. */
    private static List<Object> concurrently(Supplier<Task> first, Supplier<Task> second) throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<Task>> futures = List.of(executor.submit(first::get), executor.submit(second::get));
            List<Object> results = new ArrayList<>();
            for (Future<Task> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException exception) {
                    results.add(exception.getCause());
                }
            }
            return results;
        }
    }

    private UUID insertUser() {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("INSERT INTO flow.users (id, email, display_name, created_at) VALUES (:id, :email, 'Test', now())")
                .param("id", id).param("email", id + "@example.test").update();
        return id;
    }

    private Map<String, Object> row(UUID taskId) {
        return jdbcClient.sql("SELECT * FROM flow.tasks WHERE id = :id").param("id", taskId).query().singleRow();
    }

    private static TaskContent titled(String title) {
        return new TaskContent(title, null, null, null);
    }
}
