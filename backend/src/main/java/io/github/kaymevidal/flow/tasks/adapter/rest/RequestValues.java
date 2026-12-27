package io.github.kaymevidal.flow.tasks.adapter.rest;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;

import io.github.kaymevidal.flow.tasks.domain.InvalidTaskException;
import io.github.kaymevidal.flow.tasks.domain.Priority;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

/** Turns the text of a request into values. Null stays null. */
final class RequestValues {

    private RequestValues() {
    }

    static Priority priority(String text) {
        return oneOf("priority", text, Priority.class);
    }

    static TaskStatus status(String text) {
        return oneOf("status", text, TaskStatus.class);
    }

    static LocalDate date(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException exception) {
            throw new InvalidTaskException("dueDate", "must be a date in the format YYYY-MM-DD");
        }
    }

    private static <E extends Enum<E>> E oneOf(String field, String text, Class<E> type) {
        if (text == null) {
            return null;
        }
        E[] values = type.getEnumConstants();
        return Arrays.stream(values)
                .filter(value -> value.name().equals(text))
                .findFirst()
                .orElseThrow(() -> new InvalidTaskException(field, "must be one of " + Arrays.toString(values)));
    }
}
