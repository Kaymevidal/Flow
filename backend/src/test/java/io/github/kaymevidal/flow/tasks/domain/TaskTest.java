package io.github.kaymevidal.flow.tasks.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class TaskTest {

    private static final Instant CREATED = Instant.parse("2026-01-10T10:00:00Z");
    private static final Instant LATER = CREATED.plusSeconds(60);
    private static final String EMOJI = "\uD83D\uDE00";

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t\n"})
    void requiresATitle(String title) {
        assertThatThrownBy(() -> content(title, null))
                .isInstanceOf(InvalidTaskException.class).hasMessage("title is required");
    }

    @Test
    void trimsTheTitleBeforeMeasuringIt() {
        assertThat(content("  " + "a".repeat(200) + "  ", null).title()).isEqualTo("a".repeat(200));
    }

    @Test
    void countsCharactersAsCodePoints() {
        assertThat(content(EMOJI.repeat(200), EMOJI.repeat(10_000)).title()).hasSize(400);

        assertThatThrownBy(() -> content(EMOJI.repeat(201), null))
                .hasMessage("title must have at most 200 characters");
        assertThatThrownBy(() -> content("a", EMOJI.repeat(10_001)))
                .hasMessage("description must have at most 10000 characters");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  \n "})
    void treatsABlankDescriptionAsNone(String description) {
        assertThat(content("a", description).description()).isNull();
    }

    @Test
    void keepsTheDescriptionAsWritten() {
        assertThat(content("a", "  indented\n").description()).isEqualTo("  indented\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "a\uD800b", "\uDC00"})
    void rejectsTextThatCannotBeStored(String text) {
        assertThatThrownBy(() -> content(text, null)).hasMessageStartingWith("title contains");
        assertThatThrownBy(() -> content("a", text)).hasMessageStartingWith("description contains");
    }

    @Test
    void usesNormalPriorityWhenNoneIsGiven() {
        assertThat(content("a", null).priority()).isEqualTo(Priority.NORMAL);
    }

    @Test
    void allowsPastDueDatesButNotUnrepresentableYears() {
        assertThat(new TaskContent("a", null, null, LocalDate.of(1990, 1, 1)).dueDate()).isNotNull();
        assertThatThrownBy(() -> new TaskContent("a", null, null, LocalDate.of(10_000, 1, 1)))
                .hasMessageStartingWith("dueDate");
        assertThatThrownBy(() -> new TaskContent("a", null, null, LocalDate.of(0, 1, 1)))
                .hasMessageStartingWith("dueDate");
    }

    @Test
    void namesOnlyTheFieldsThatDiffer() {
        TaskContent before = new TaskContent("a", "b", Priority.LOW, null);
        TaskContent after = new TaskContent(" a ", "c", Priority.LOW, LocalDate.of(2026, 2, 1));

        assertThat(before.fieldsChangedBy(after)).containsExactlyInAnyOrder("description", "dueDate");
    }

    @Test
    void startsOpenAtVersionZero() {
        Task task = newTask();

        assertThat(task.status()).isEqualTo(TaskStatus.OPEN);
        assertThat(task.version()).isZero();
        assertThat(task.updatedAt()).isEqualTo(task.createdAt());
    }

    @Test
    void advancesTheVersionOnlyWhenAnEditChangesSomething() {
        Task task = newTask();

        assertThat(task.edit(content("a", "  "), LATER)).isSameAs(task);

        Task edited = task.edit(content("b", null), LATER);
        assertThat(edited.version()).isEqualTo(1);
        assertThat(edited.updatedAt()).isEqualTo(LATER);
        assertThat(edited.createdAt()).isEqualTo(CREATED);
    }

    @Test
    void completesOnlyOnce() {
        Task completed = newTask().complete(LATER);

        assertThat(completed.status()).isEqualTo(TaskStatus.COMPLETED);
        assertThat(completed.completedAt()).isEqualTo(LATER);
        assertThat(completed.version()).isEqualTo(1);
        assertThat(completed.complete(LATER.plusSeconds(60))).isSameAs(completed);
    }

    @Test
    void reopensOnlyACompletedTask() {
        Task open = newTask();
        assertThat(open.reopen(LATER)).isSameAs(open);

        Task reopened = open.complete(LATER).reopen(LATER.plusSeconds(60));

        assertThat(reopened.status()).isEqualTo(TaskStatus.OPEN);
        assertThat(reopened.completedAt()).isNull();
        assertThat(reopened.updatedAt()).isEqualTo(LATER.plusSeconds(60));
        assertThat(reopened.createdAt()).isEqualTo(CREATED);
        assertThat(reopened.content()).isEqualTo(open.content());
        assertThat(reopened.version()).isEqualTo(2);
        assertThat(reopened.reopen(LATER.plusSeconds(120))).isSameAs(reopened);
        assertThat(reopened.complete(LATER.plusSeconds(120)).completedAt()).isEqualTo(LATER.plusSeconds(120));
    }

    private static Task newTask() {
        return Task.create(UUID.randomUUID(), UUID.randomUUID(), content("a", null), CREATED);
    }

    private static TaskContent content(String title, String description) {
        return new TaskContent(title, description, null, null);
    }
}
