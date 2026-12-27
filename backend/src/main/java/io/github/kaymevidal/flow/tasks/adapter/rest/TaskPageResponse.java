package io.github.kaymevidal.flow.tasks.adapter.rest;

import java.util.List;

import io.github.kaymevidal.flow.tasks.application.TaskPage;

record TaskPageResponse(List<TaskResponse> items, int page, int size, long totalItems) {

    static TaskPageResponse from(TaskPage page) {
        return new TaskPageResponse(page.items().stream().map(TaskResponse::from).toList(), page.page(), page.size(),
                page.totalItems());
    }
}
