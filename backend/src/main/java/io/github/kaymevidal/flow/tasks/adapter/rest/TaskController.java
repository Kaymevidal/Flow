package io.github.kaymevidal.flow.tasks.adapter.rest;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.kaymevidal.flow.identity.CurrentUser;
import io.github.kaymevidal.flow.tasks.application.TaskService;
import io.github.kaymevidal.flow.tasks.domain.Task;

@RestController
@RequestMapping("/tasks")
class TaskController {

    private final TaskService tasks;
    private final CurrentUser currentUser;

    TaskController(TaskService tasks, CurrentUser currentUser) {
        this.tasks = tasks;
        this.currentUser = currentUser;
    }

    @PostMapping
    ResponseEntity<TaskResponse> create(@RequestBody CreateTaskRequest request) {
        Task task = tasks.create(currentUser.id(), request.content());
        return ResponseEntity.created(URI.create("/tasks/" + task.id())).body(TaskResponse.from(task));
    }

    @GetMapping
    TaskPageResponse list(@RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return TaskPageResponse.from(tasks.list(currentUser.id(), RequestValues.status(status), page, size));
    }

    @GetMapping("/{id}")
    TaskResponse get(@PathVariable UUID id) {
        return TaskResponse.from(tasks.get(currentUser.id(), id));
    }

    @PutMapping("/{id}")
    TaskResponse edit(@PathVariable UUID id, @RequestBody UpdateTaskRequest request) {
        return TaskResponse.from(
                tasks.edit(currentUser.id(), id, request.expectedVersion(), request.content()));
    }

    @PostMapping("/{id}/completion")
    TaskResponse complete(@PathVariable UUID id) {
        return TaskResponse.from(tasks.complete(currentUser.id(), id));
    }

    @DeleteMapping("/{id}/completion")
    TaskResponse reopen(@PathVariable UUID id) {
        return TaskResponse.from(tasks.reopen(currentUser.id(), id));
    }
}
