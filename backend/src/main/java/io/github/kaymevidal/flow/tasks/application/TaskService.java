package io.github.kaymevidal.flow.tasks.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import io.github.kaymevidal.flow.audit.AuditEntry;
import io.github.kaymevidal.flow.audit.AuditTrail;
import io.github.kaymevidal.flow.tasks.domain.InvalidTaskException;
import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskContent;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

/**
 * The task use cases. Each one is a transaction, so a change and its audit entry are confirmed or undone together.
 */
@Service
public class TaskService {

    private static final int MAX_PAGE_SIZE = 100;

    private final TaskRepository tasks;
    private final AuditTrail auditTrail;
    private final Clock clock;

    public TaskService(TaskRepository tasks, AuditTrail auditTrail, Clock clock) {
        this.tasks = tasks;
        this.auditTrail = auditTrail;
        this.clock = clock;
    }

    @Transactional
    public Task create(UUID userId, TaskContent content) {
        Task task = Task.create(UUID.randomUUID(), userId, content, clock.instant());
        tasks.insert(task);
        audit("TASK_CREATED", task, Set.of());
        return task;
    }

    @Transactional(readOnly = true)
    public Task get(UUID userId, UUID taskId) {
        return tasks.find(userId, taskId).orElseThrow(TaskNotFoundException::new);
    }

    /** Repeatable read keeps the total consistent with the items. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TaskPage list(UUID userId, TaskStatus status, int page, int size) {
        if (page < 0) {
            throw new InvalidTaskException("page", "must not be negative");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidTaskException("size", "must be between 1 and " + MAX_PAGE_SIZE);
        }
        return new TaskPage(tasks.list(userId, status, size, (long) page * size), page, size,
                tasks.count(userId, status));
    }

    @Transactional
    public Task edit(UUID userId, UUID taskId, long expectedVersion, TaskContent content) {
        Task current = get(userId, taskId);
        if (current.version() != expectedVersion) {
            throw new TaskVersionConflictException();
        }
        Task edited = current.edit(content, clock.instant());
        if (edited == current) {
            return current;
        }
        // The version is checked again by the write: another transaction may have changed the task since the read.
        if (!tasks.update(edited, expectedVersion)) {
            throw new TaskVersionConflictException();
        }
        audit("TASK_UPDATED", edited, current.content().fieldsChangedBy(content));
        return edited;
    }

    @Transactional
    public Task complete(UUID userId, UUID taskId) {
        return changeStatus(userId, taskId, Task::complete, tasks::markCompleted, "TASK_COMPLETED");
    }

    @Transactional
    public Task reopen(UUID userId, UUID taskId) {
        return changeStatus(userId, taskId, Task::reopen, tasks::markReopened, "TASK_REOPENED");
    }

    /**
     * Applies a change of status that is idempotent: nothing is written or audited when the task is already there.
     *
     * @param write writes only if the stored task still has the previous status
     */
    private Task changeStatus(UUID userId, UUID taskId, BiFunction<Task, Instant, Task> change,
            Function<Task, Optional<Task>> write, String operation) {
        Task current = get(userId, taskId);
        Task changed = change.apply(current, clock.instant());
        if (changed == current) {
            return current;
        }
        return write.apply(changed)
                .map(stored -> {
                    audit(operation, stored, Set.of());
                    return stored;
                })
                // Changed by a concurrent request, which also audited it.
                .orElseGet(() -> get(userId, taskId));
    }

    private void audit(String operation, Task task, Set<String> changedFields) {
        auditTrail.record(new AuditEntry(task.userId(), AuditEntry.ActorType.PERSON, AuditEntry.Channel.WEB,
                operation, "TASK", task.id(), AuditEntry.Outcome.SUCCESS, changedFields));
    }
}
