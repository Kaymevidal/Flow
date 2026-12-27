package io.github.kaymevidal.flow.tasks.adapter.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import io.github.kaymevidal.flow.tasks.application.TaskRepository;
import io.github.kaymevidal.flow.tasks.domain.Priority;
import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskContent;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

@Repository
class JdbcTaskRepository implements TaskRepository {

    private static final String COLUMNS =
            "id, user_id, title, description, priority, due_date, completed_at, created_at, updated_at, version";

    private final JdbcClient jdbcClient;

    JdbcTaskRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void insert(Task task) {
        jdbcClient.sql("INSERT INTO flow.tasks (" + COLUMNS + ") VALUES (:id, :userId, :title, :description, "
                        + ":priority, :dueDate, :completedAt, :createdAt, :updatedAt, :version)")
                .param("id", task.id())
                .param("userId", task.userId())
                .param("title", task.content().title())
                .param("description", task.content().description())
                .param("priority", task.content().priority().name())
                .param("dueDate", task.content().dueDate())
                .param("completedAt", toColumn(task.completedAt()))
                .param("createdAt", toColumn(task.createdAt()))
                .param("updatedAt", toColumn(task.updatedAt()))
                .param("version", task.version())
                .update();
    }

    @Override
    public Optional<Task> find(UUID userId, UUID taskId) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM flow.tasks WHERE user_id = :userId AND id = :id")
                .param("userId", userId)
                .param("id", taskId)
                .query(JdbcTaskRepository::toTask)
                .optional();
    }

    @Override
    public List<Task> list(UUID userId, TaskStatus status, int limit, long offset) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM flow.tasks WHERE user_id = :userId" + filter(status)
                        + " ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset")
                .param("userId", userId)
                .param("limit", limit)
                .param("offset", offset)
                .query(JdbcTaskRepository::toTask)
                .list();
    }

    @Override
    public long count(UUID userId, TaskStatus status) {
        return jdbcClient.sql("SELECT count(*) FROM flow.tasks WHERE user_id = :userId" + filter(status))
                .param("userId", userId)
                .query(Long.class)
                .single();
    }

    @Override
    public boolean update(Task task, long expectedVersion) {
        return jdbcClient.sql("UPDATE flow.tasks SET title = :title, description = :description, "
                        + "priority = :priority, due_date = :dueDate, updated_at = :updatedAt, version = :version "
                        + "WHERE user_id = :userId AND id = :id AND version = :expectedVersion")
                .param("title", task.content().title())
                .param("description", task.content().description())
                .param("priority", task.content().priority().name())
                .param("dueDate", task.content().dueDate())
                .param("updatedAt", toColumn(task.updatedAt()))
                .param("version", task.version())
                .param("userId", task.userId())
                .param("id", task.id())
                .param("expectedVersion", expectedVersion)
                .update() == 1;
    }

    @Override
    public Optional<Task> markCompleted(Task task) {
        return writeCompletion(task, "IS NULL");
    }

    @Override
    public Optional<Task> markReopened(Task task) {
        return writeCompletion(task, "IS NOT NULL");
    }

    private Optional<Task> writeCompletion(Task task, String storedCompletion) {
        // The version is incremented in the database, so a concurrent edit is neither lost nor overwritten.
        return jdbcClient.sql("UPDATE flow.tasks SET completed_at = :completedAt, updated_at = :updatedAt, "
                        + "version = version + 1 WHERE user_id = :userId AND id = :id AND completed_at "
                        + storedCompletion + " RETURNING " + COLUMNS)
                .param("completedAt", toColumn(task.completedAt()))
                .param("updatedAt", toColumn(task.updatedAt()))
                .param("userId", task.userId())
                .param("id", task.id())
                .query(JdbcTaskRepository::toTask)
                .optional();
    }

    private static String filter(TaskStatus status) {
        if (status == null) {
            return "";
        }
        return status == TaskStatus.OPEN ? " AND completed_at IS NULL" : " AND completed_at IS NOT NULL";
    }

    private static OffsetDateTime toColumn(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant toInstant(ResultSet row, String column) throws SQLException {
        OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static Task toTask(ResultSet row, int rowNumber) throws SQLException {
        TaskContent content = new TaskContent(row.getString("title"), row.getString("description"),
                Priority.valueOf(row.getString("priority")), row.getObject("due_date", LocalDate.class));
        return new Task(row.getObject("id", UUID.class), row.getObject("user_id", UUID.class), content,
                toInstant(row, "completed_at"), toInstant(row, "created_at"), toInstant(row, "updated_at"),
                row.getLong("version"));
    }
}
