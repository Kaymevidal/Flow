package io.github.kaymevidal.flow.tasks.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

/**
 * Persistence port. Every operation is restricted to the owner; there is deliberately no search by id alone.
 */
public interface TaskRepository {

    void insert(Task task);

    Optional<Task> find(UUID userId, UUID taskId);

    /**
     * Newest first, then by id.
     *
     * @param status null for every status
     */
    List<Task> list(UUID userId, TaskStatus status, int limit, long offset);

    /** @param status null for every status */
    long count(UUID userId, TaskStatus status);

    /**
     * Writes the content of an edited task, only if the stored version is still the expected one.
     *
     * @return false when nothing was written
     */
    boolean update(Task task, long expectedVersion);

    /**
     * Writes the completion, only if the stored task is still open. The content is left untouched.
     *
     * @return the task as stored, or empty when nothing was written
     */
    Optional<Task> markCompleted(Task task);

    /**
     * Writes the reopening, only if the stored task is still completed. The content is left untouched.
     *
     * @return the task as stored, or empty when nothing was written
     */
    Optional<Task> markReopened(Task task);
}
