package io.github.kaymevidal.flow.tasks.domain;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * What the person writes about a task, always valid and normalized.
 *
 * @param title       without surrounding white space
 * @param description null when there is none
 * @param priority    {@code NORMAL} when none is given
 * @param dueDate     optional; past dates are allowed
 */
public record TaskContent(String title, String description, Priority priority, LocalDate dueDate) {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 10_000;

    /** Keeps dates within what both ISO 8601 and PostgreSQL represent without surprises. */
    private static final int MAX_YEAR = 9999;

    public TaskContent {
        if (title == null || title.isBlank()) {
            throw new InvalidTaskException("title", "is required");
        }
        title = title.strip();
        requireStorable("title", title, MAX_TITLE_LENGTH);
        if (description != null && description.isBlank()) {
            description = null;
        }
        if (description != null) {
            requireStorable("description", description, MAX_DESCRIPTION_LENGTH);
        }
        priority = Objects.requireNonNullElse(priority, Priority.NORMAL);
        if (dueDate != null && (dueDate.getYear() < 1 || dueDate.getYear() > MAX_YEAR)) {
            throw new InvalidTaskException("dueDate", "must have a year between 1 and " + MAX_YEAR);
        }
    }

    /** Names, never values, of the fields that differ. */
    public Set<String> fieldsChangedBy(TaskContent other) {
        Set<String> changed = new LinkedHashSet<>();
        if (!title.equals(other.title)) {
            changed.add("title");
        }
        if (!Objects.equals(description, other.description)) {
            changed.add("description");
        }
        if (priority != other.priority) {
            changed.add("priority");
        }
        if (!Objects.equals(dueDate, other.dueDate)) {
            changed.add("dueDate");
        }
        return changed;
    }

    private static void requireStorable(String field, String text, int maxLength) {
        // PostgreSQL counts characters as code points, not as Java chars.
        if (text.codePointCount(0, text.length()) > maxLength) {
            throw new InvalidTaskException(field, "must have at most " + maxLength + " characters");
        }
        // PostgreSQL cannot store U+0000, and an unpaired surrogate would be silently replaced on the way in.
        if (text.codePoints().anyMatch(c -> c == 0 || (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE))) {
            throw new InvalidTaskException(field, "contains a character that cannot be stored");
        }
    }
}
