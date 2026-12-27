package io.github.kaymevidal.flow.tasks.adapter.rest;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import io.github.kaymevidal.flow.tasks.domain.Priority;
import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

/** A task as the API shows it. The owner is never exposed. */
record TaskResponse(UUID id, String title, String description, Priority priority, LocalDate dueDate,
        TaskStatus status, Instant completedAt, Instant createdAt, Instant updatedAt, long version) {

    static TaskResponse from(Task task) {
        return new TaskResponse(task.id(), task.content().title(), task.content().description(),
                task.content().priority(), task.content().dueDate(), task.status(), task.completedAt(),
                task.createdAt(), task.updatedAt(), task.version());
    }
}
