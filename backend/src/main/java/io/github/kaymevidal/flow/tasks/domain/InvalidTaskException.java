package io.github.kaymevidal.flow.tasks.domain;

/** A value that breaks a task rule. The message names the field, never repeats the value and is safe to show. */
public class InvalidTaskException extends RuntimeException {

    public InvalidTaskException(String field, String problem) {
        super(field + " " + problem);
    }
}
