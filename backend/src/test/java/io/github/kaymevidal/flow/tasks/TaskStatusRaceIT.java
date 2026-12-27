package io.github.kaymevidal.flow.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.kaymevidal.flow.PostgresTestDatabase;
import io.github.kaymevidal.flow.tasks.application.TaskRepository;
import io.github.kaymevidal.flow.tasks.application.TaskService;
import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskContent;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Completion and reopening racing each other: one version step and one audit entry for each real change. */
@Testcontainers
@SpringBootTest
class TaskStatusRaceIT {

    @Container
    private static final PostgreSQLContainer DATABASE = PostgresTestDatabase.create();

    @Autowired
    private TaskService service;

    @Autowired
    private JdbcClient jdbcClient;

    @MockitoSpyBean
    private TaskRepository repository;

    private UUID user;

    @DynamicPropertySource
    static void configureApplication(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.configureApplication(registry, DATABASE);
    }

    @BeforeEach
    void createUser() {
        user = UUID.randomUUID();
        jdbcClient.sql("INSERT INTO flow.users (id, email, display_name, created_at) VALUES (:id, :email, 'T', now())")
                .param("id", user).param("email", user + "@example.test").update();
    }

    /**
     * A reopening reads a completed task and stalls; meanwhile the task is reopened and completed again. The stale
     * request then reopens the newer completion: the version must follow the stored one, not the one it read.
     */
    @Test
    void countsFromTheStoredVersionAfterAStaleRead() throws Exception {
        Task completed = service.complete(user, create().id());
        CountDownLatch read = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Object found = invocation.callRealMethod();
            if (first.getAndSet(false)) {
                read.countDown();
                assertThat(resume.await(20, TimeUnit.SECONDS)).isTrue();
            }
            return found;
        }).when(repository).find(any(), any());

        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<Task> stale = executor.submit(() -> service.reopen(user, completed.id()));
            assertThat(read.await(20, TimeUnit.SECONDS)).isTrue();
            service.reopen(user, completed.id());
            service.complete(user, completed.id());
            resume.countDown();

            Task result = stale.get(20, TimeUnit.SECONDS);

            assertThat(result).isEqualTo(service.get(user, completed.id()));
            assertThat(result.status()).isEqualTo(TaskStatus.OPEN);
            assertThat(result.version()).isEqualTo(4);
        }
        assertThat(operations(completed.id())).containsExactly("TASK_CREATED", "TASK_COMPLETED", "TASK_REOPENED",
                "TASK_COMPLETED", "TASK_REOPENED");
    }

    /** Whatever the interleaving, state, version and audit trail must tell the same story. */
    @Test
    void staysConsistentWhileManyRequestsCompleteAndReopen() throws Exception {
        UUID task = create().id();

        try (var executor = Executors.newFixedThreadPool(8)) {
            List<Future<?>> requests = new ArrayList<>();
            for (int i = 0; i < 400; i++) {
                boolean complete = (i * 7 + i / 8) % 2 == 0;
                requests.add(executor.submit(() -> complete ? service.complete(user, task)
                        : service.reopen(user, task)));
            }
            for (Future<?> request : requests) {
                request.get(60, TimeUnit.SECONDS);
            }
        }

        Task stored = service.get(user, task);
        List<String> operations = operations(task);
        long completions = operations.stream().filter("TASK_COMPLETED"::equals).count();
        long reopenings = operations.stream().filter("TASK_REOPENED"::equals).count();
        assertThat(completions).isPositive();
        assertThat(stored.version()).isEqualTo(completions + reopenings);
        assertThat(completions - reopenings).isEqualTo(stored.status() == TaskStatus.COMPLETED ? 1 : 0);
    }

    private Task create() {
        return service.create(user, new TaskContent("task", null, null, null));
    }

    private List<String> operations(UUID task) {
        return jdbcClient.sql("SELECT operation FROM flow.audit_entries WHERE target_id = :id ORDER BY occurred_at")
                .param("id", task).query(String.class).list();
    }
}
