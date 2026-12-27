package io.github.kaymevidal.flow.tasks.application;

/** The task does not exist or belongs to someone else; callers cannot tell which. */
public class TaskNotFoundException extends RuntimeException {

    public TaskNotFoundException() {
        super("Task not found");
    }
}
