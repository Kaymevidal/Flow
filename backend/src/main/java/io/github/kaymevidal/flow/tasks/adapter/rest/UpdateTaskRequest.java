package io.github.kaymevidal.flow.tasks.adapter.rest;

import java.math.BigDecimal;

import io.github.kaymevidal.flow.tasks.domain.InvalidTaskException;
import io.github.kaymevidal.flow.tasks.domain.TaskContent;

/**
 * Body of a replacement: an absent description or due date removes it.
 *
 * @param version read as a decimal so that a fraction is refused instead of truncated
 */
record UpdateTaskRequest(String title, String description, String priority, String dueDate, BigDecimal version) {

    TaskContent content() {
        if (priority == null) {
            throw new InvalidTaskException("priority", "is required");
        }
        return new TaskContent(title, description, RequestValues.priority(priority), RequestValues.date(dueDate));
    }

    long expectedVersion() {
        if (version == null) {
            throw new InvalidTaskException("version", "is required");
        }
        try {
            return version.longValueExact();
        } catch (ArithmeticException exception) {
            throw new InvalidTaskException("version", "must be a whole number");
        }
    }
}
