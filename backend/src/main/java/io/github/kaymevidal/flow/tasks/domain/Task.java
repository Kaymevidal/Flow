package io.github.kaymevidal.flow.tasks.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A task of one person. Immutable: a change produces a new instance with the next version.
 *
 * @param completedAt null while the task is open
 */
public record Task(UUID id, UUID userId, TaskContent content, Instant completedAt, Instant createdAt,
        Instant updatedAt, long version) {

    public Task {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static Task create(UUID id, UUID userId, TaskContent content, Instant now) {
        return new Task(id, userId, content, null, now, now, 0);
    }

    public TaskStatus status() {
        return completedAt == null ? TaskStatus.OPEN : TaskStatus.COMPLETED;
    }

    /** Returns this same instance when nothing would change. */
    public Task edit(TaskContent newContent, Instant now) {
        if (content.equals(newContent)) {
            return this;
        }
        return new Task(id, userId, newContent, completedAt, createdAt, now, version + 1);
    }

    /** Idempotent: a completed task is returned as it is, keeping the original instant. */
    public Task complete(Instant now) {
        if (completedAt != null) {
            return this;
        }
        return new Task(id, userId, content, now, createdAt, now, version + 1);
    }

    /** Idempotent: an open task is returned as it is. */
    public Task reopen(Instant now) {
        if (completedAt == null) {
            return this;
        }
        return new Task(id, userId, content, null, createdAt, now, version + 1);
    }
}
