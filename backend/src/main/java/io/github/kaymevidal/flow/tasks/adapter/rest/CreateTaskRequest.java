package io.github.kaymevidal.flow.tasks.adapter.rest;

import io.github.kaymevidal.flow.tasks.domain.TaskContent;

/** Body of a creation. Values arrive as text so that a wrong one is reported by the name of its field. */
record CreateTaskRequest(String title, String description, String priority, String dueDate) {

    TaskContent content() {
        return new TaskContent(title, description, RequestValues.priority(priority), RequestValues.date(dueDate));
    }
}
