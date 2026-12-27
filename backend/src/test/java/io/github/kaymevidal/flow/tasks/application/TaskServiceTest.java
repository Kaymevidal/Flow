package io.github.kaymevidal.flow.tasks.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.github.kaymevidal.flow.audit.AuditEntry;
import io.github.kaymevidal.flow.audit.AuditTrail;
import io.github.kaymevidal.flow.tasks.domain.InvalidTaskException;
import io.github.kaymevidal.flow.tasks.domain.Priority;
import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskContent;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    private static final Instant CREATED = Instant.parse("2026-01-10T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-01-11T12:00:00.000001Z");
    private static final UUID USER = UUID.randomUUID();
    private static final TaskContent CONTENT = new TaskContent("secret title", null, Priority.NORMAL, null);

    @Mock
    private TaskRepository repository;

    @Mock
    private AuditTrail auditTrail;

    @Captor
    private ArgumentCaptor<AuditEntry> entry;

    private TaskService service;

    private final Task task = Task.create(UUID.randomUUID(), USER, CONTENT, CREATED);

    @BeforeEach
    void createService() {
        service = new TaskService(repository, auditTrail, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createsAndAuditsWithoutContent() {
        Task created = service.create(USER, CONTENT);

        verify(repository).insert(created);
        assertThat(created.userId()).isEqualTo(USER);
        assertThat(created.createdAt()).isEqualTo(NOW);
        assertAudited("TASK_CREATED", created, Set.of());
    }

    @Test
    void reportsAMissingTaskOnEveryOperationOnOneTask() {
        UUID id = UUID.randomUUID();
        when(repository.find(USER, id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(USER, id)).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> service.edit(USER, id, 0, CONTENT)).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> service.complete(USER, id)).isInstanceOf(TaskNotFoundException.class);
        assertThatThrownBy(() -> service.reopen(USER, id)).isInstanceOf(TaskNotFoundException.class);
        verifyNoInteractions(auditTrail);
    }

    @Test
    void editsAndAuditsTheNamesOfTheChangedFields() {
        stored(task);
        when(repository.update(any(), org.mockito.ArgumentMatchers.eq(0L))).thenReturn(true);

        Task edited = service.edit(USER, task.id(), 0, new TaskContent("new", null, Priority.HIGH, null));

        assertThat(edited.version()).isEqualTo(1);
        assertThat(edited.updatedAt()).isEqualTo(NOW);
        assertAudited("TASK_UPDATED", edited, Set.of("title", "priority"));
    }

    @Test
    void writesNothingWhenAnEditChangesNothing() {
        stored(task);

        assertThat(service.edit(USER, task.id(), 0, CONTENT)).isSameAs(task);

        verify(repository, never()).update(any(), org.mockito.ArgumentMatchers.anyLong());
        verifyNoInteractions(auditTrail);
    }

    @Test
    void refusesAStaleVersionBeforeWriting() {
        stored(task);

        assertThatThrownBy(() -> service.edit(USER, task.id(), 7, CONTENT))
                .isInstanceOf(TaskVersionConflictException.class);

        verify(repository, never()).update(any(), org.mockito.ArgumentMatchers.anyLong());
        verifyNoInteractions(auditTrail);
    }

    @Test
    void reportsAConflictDetectedByTheWrite() {
        stored(task);
        when(repository.update(any(), org.mockito.ArgumentMatchers.eq(0L))).thenReturn(false);

        assertThatThrownBy(() -> service.edit(USER, task.id(), 0, new TaskContent("new", null, null, null)))
                .isInstanceOf(TaskVersionConflictException.class);

        verifyNoInteractions(auditTrail);
    }

    @Test
    void completesAndAudits() {
        stored(task);
        Task completed = task.complete(NOW);
        when(repository.markCompleted(completed)).thenReturn(Optional.of(completed));

        assertThat(service.complete(USER, task.id())).isEqualTo(completed);

        assertAudited("TASK_COMPLETED", completed, Set.of());
    }

    @Test
    void doesNothingWhenAlreadyCompleted() {
        Task completed = task.complete(CREATED);
        stored(completed);

        assertThat(service.complete(USER, task.id())).isSameAs(completed);

        verify(repository, never()).markCompleted(any());
        verifyNoInteractions(auditTrail);
    }

    @Test
    void returnsTheStoredTaskWithoutAuditingWhenAnotherRequestCompletedIt() {
        Task completedElsewhere = task.complete(CREATED);
        when(repository.find(USER, task.id()))
                .thenReturn(Optional.of(task), Optional.of(completedElsewhere));
        when(repository.markCompleted(any())).thenReturn(Optional.empty());

        assertThat(service.complete(USER, task.id())).isEqualTo(completedElsewhere);

        verifyNoInteractions(auditTrail);
    }

    @Test
    void reopensAndAuditsWithoutContent() {
        Task completed = task.complete(CREATED);
        stored(completed);
        Task reopened = completed.reopen(NOW);
        when(repository.markReopened(reopened)).thenReturn(Optional.of(reopened));

        assertThat(service.reopen(USER, task.id())).isEqualTo(reopened);

        assertAudited("TASK_REOPENED", reopened, Set.of());
    }

    @Test
    void doesNothingWhenAlreadyOpen() {
        stored(task);

        assertThat(service.reopen(USER, task.id())).isSameAs(task);

        verify(repository, never()).markReopened(any());
        verifyNoInteractions(auditTrail);
    }

    @Test
    void returnsTheStoredTaskWithoutAuditingWhenAnotherRequestReopenedIt() {
        Task completed = task.complete(CREATED);
        Task reopenedElsewhere = completed.reopen(CREATED);
        when(repository.find(USER, task.id()))
                .thenReturn(Optional.of(completed), Optional.of(reopenedElsewhere));
        when(repository.markReopened(any())).thenReturn(Optional.empty());

        assertThat(service.reopen(USER, task.id())).isEqualTo(reopenedElsewhere);

        verifyNoInteractions(auditTrail);
    }

    @Test
    void pagesWithoutOverflowingTheOffset() {
        when(repository.list(USER, TaskStatus.OPEN, 100, 100L * Integer.MAX_VALUE)).thenReturn(List.of());
        when(repository.count(USER, TaskStatus.OPEN)).thenReturn(3L);

        TaskPage page = service.list(USER, TaskStatus.OPEN, Integer.MAX_VALUE, 100);

        assertThat(page.totalItems()).isEqualTo(3);
        assertThat(page.items()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"-1, 20", "0, 0", "0, 101"})
    void refusesBadPaging(int page, int size) {
        assertThatThrownBy(() -> service.list(USER, null, page, size)).isInstanceOf(InvalidTaskException.class);

        verifyNoInteractions(repository);
    }

    private void stored(Task stored) {
        when(repository.find(USER, stored.id())).thenReturn(Optional.of(stored));
    }

    private void assertAudited(String operation, Task target, Set<String> changedFields) {
        verify(auditTrail).record(entry.capture());
        assertThat(entry.getValue()).isEqualTo(new AuditEntry(USER, AuditEntry.ActorType.PERSON,
                AuditEntry.Channel.WEB, operation, "TASK", target.id(), AuditEntry.Outcome.SUCCESS, changedFields));
    }
}
