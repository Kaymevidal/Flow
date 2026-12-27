package io.github.kaymevidal.flow.tasks.application;

import java.util.List;

import io.github.kaymevidal.flow.tasks.domain.Task;

public record TaskPage(List<Task> items, int page, int size, long totalItems) {
}
