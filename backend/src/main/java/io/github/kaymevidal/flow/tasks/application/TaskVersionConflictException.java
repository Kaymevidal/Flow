package io.github.kaymevidal.flow.tasks.application;

public class TaskVersionConflictException extends RuntimeException {

    public TaskVersionConflictException() {
        super("The task was changed after the given version");
    }
}
