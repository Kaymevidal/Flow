package io.github.kaymevidal.flow.tasks.adapter.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.kaymevidal.flow.JsonConfiguration;
import io.github.kaymevidal.flow.identity.CurrentUser;
import io.github.kaymevidal.flow.tasks.application.TaskNotFoundException;
import io.github.kaymevidal.flow.tasks.application.TaskPage;
import io.github.kaymevidal.flow.tasks.application.TaskService;
import io.github.kaymevidal.flow.tasks.application.TaskVersionConflictException;
import io.github.kaymevidal.flow.tasks.domain.Priority;
import io.github.kaymevidal.flow.tasks.domain.Task;
import io.github.kaymevidal.flow.tasks.domain.TaskContent;
import io.github.kaymevidal.flow.tasks.domain.TaskStatus;

/** The contract alone. Authentication, CSRF and isolation are proved over real HTTP by TaskIsolationIT. */
@AutoConfigureMockMvc(addFilters = false)
@Import(JsonConfiguration.class)
@WebMvcTest(controllers = TaskController.class,
        properties = "spring.jackson.deserialization.fail-on-unknown-properties=true")
class TaskControllerTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID ID = UUID.randomUUID();
    private static final Instant CREATED = Instant.parse("2026-01-10T10:00:00.123456Z");
    private static final TaskContent CONTENT =
            new TaskContent("Write report", "Draft", Priority.HIGH, LocalDate.of(2026, 2, 1));
    private static final Task TASK = Task.create(ID, USER, CONTENT, CREATED);
    private static final String VALID_UPDATE = "{\"title\":\"a\",\"priority\":\"LOW\",\"version\":0}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TaskService service;

    @MockitoBean
    private CurrentUser currentUser;

    @BeforeEach
    void authenticate() {
        when(currentUser.id()).thenReturn(USER);
    }

    @Test
    void createsATaskForTheCurrentUser() throws Exception {
        when(service.create(USER, CONTENT)).thenReturn(TASK);

        send(post("/tasks"), "{\"title\":\" Write report \",\"description\":\"Draft\",\"priority\":\"HIGH\","
                + "\"dueDate\":\"2026-02-01\"}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/tasks/" + ID))
                .andExpect(content().json("""
                        {"id":"%s","title":"Write report","description":"Draft","priority":"HIGH",
                         "dueDate":"2026-02-01","status":"OPEN","completedAt":null,
                         "createdAt":"2026-01-10T10:00:00.123456Z","updatedAt":"2026-01-10T10:00:00.123456Z",
                         "version":0}""".formatted(ID)))
                .andExpect(jsonPath("$.userId").doesNotExist());
    }

    @Test
    void createsWithNormalPriorityByDefault() throws Exception {
        TaskContent expected = new TaskContent("a", null, Priority.NORMAL, null);
        when(service.create(USER, expected)).thenReturn(Task.create(ID, USER, expected, CREATED));

        send(post("/tasks"), "{\"title\":\"a\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.priority").value("NORMAL"));
    }

    @Test
    void listsWithDefaultPaging() throws Exception {
        when(service.list(USER, null, 0, 20)).thenReturn(new TaskPage(List.of(TASK), 0, 20, 1));

        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(ID.toString()))
                .andExpect(jsonPath("$.items[0].userId").doesNotExist())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @Test
    void passesTheFilterAndPagingOn() throws Exception {
        when(service.list(USER, TaskStatus.COMPLETED, 2, 5)).thenReturn(new TaskPage(List.of(), 2, 5, 0));

        mvc.perform(get("/tasks?status=COMPLETED&page=2&size=5")).andExpect(status().isOk());

        verify(service).list(USER, TaskStatus.COMPLETED, 2, 5);
    }

    @Test
    void readsEditsAndCompletesOneTask() throws Exception {
        when(service.get(USER, ID)).thenReturn(TASK);
        when(service.edit(USER, ID, 0, new TaskContent("a", null, Priority.LOW, null))).thenReturn(TASK);
        when(service.complete(USER, ID)).thenReturn(TASK.complete(CREATED));

        mvc.perform(get("/tasks/{id}", ID)).andExpect(status().isOk()).andExpect(jsonPath("$.title")
                .value("Write report"));
        send(put("/tasks/{id}", ID), VALID_UPDATE).andExpect(status().isOk());
        mvc.perform(post("/tasks/{id}/completion", ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").value(CREATED.toString()));
    }

    @Test
    void answersNotFoundInTheSameWayForEveryOperation() throws Exception {
        when(service.get(USER, ID)).thenThrow(new TaskNotFoundException());
        when(service.complete(USER, ID)).thenThrow(new TaskNotFoundException());
        when(service.edit(USER, ID, 0, new TaskContent("a", null, Priority.LOW, null)))
                .thenThrow(new TaskNotFoundException());

        for (ResultActions result : List.of(mvc.perform(get("/tasks/{id}", ID)),
                mvc.perform(post("/tasks/{id}/completion", ID)), send(put("/tasks/{id}", ID), VALID_UPDATE))) {
            assertProblem(result, 404, "Task not found");
        }
    }

    @Test
    void reopensATask() throws Exception {
        when(service.reopen(USER, ID)).thenReturn(TASK.complete(CREATED).reopen(CREATED));

        mvc.perform(delete("/tasks/{id}/completion", ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(content().json("{\"completedAt\":null,\"version\":2}"))
                .andExpect(jsonPath("$.userId").doesNotExist());
    }

    @Test
    void answersNotFoundWhenReopeningAsForTheOtherOperations() throws Exception {
        when(service.reopen(USER, ID)).thenThrow(new TaskNotFoundException());

        assertProblem(mvc.perform(delete("/tasks/{id}/completion", ID)), 404, "Task not found");
    }

    @Test
    void refusesToReopenAnInvalidAddress() throws Exception {
        mvc.perform(delete("/tasks/abc/completion")).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(service);
    }

    @Test
    void answersConflictForAStaleVersion() throws Exception {
        when(service.edit(USER, ID, 0, new TaskContent("a", null, Priority.LOW, null)))
                .thenThrow(new TaskVersionConflictException());

        assertProblem(send(put("/tasks/{id}", ID), VALID_UPDATE), 409, "read it again");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"title":                                     | valid JSON object
            []                                            | valid JSON object
            null                                          | valid JSON object
            {}                                            | title is required
            {"title":"a","userId":"x"}                    | userId is not an accepted property
            {"title":"a","version":1}                     | version is not an accepted property
            {"title":{"x":1}}                             | title has a value of the wrong type
            {"title":"a\\u0000"}                          | title contains
            {"title":"a","priority":"URGENT"}             | priority must be one of
            {"title":"a","priority":"low"}                | priority must be one of
            {"title":"a","dueDate":"2026-02-30"}          | dueDate must be a date
            {"title":"a","dueDate":"+10000-01-01"}        | dueDate must have a year
            """)
    void refusesAnInvalidCreation(String body, String detail) throws Exception {
        assertProblem(send(post("/tasks"), body), 400, detail);

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"title":"a","priority":"LOW"}                              | version is required
            {"title":"a","priority":"LOW","version":1.5}                | version must be a whole number
            {"title":"a","priority":"LOW","version":"x"}                | version has a value of the wrong type
            {"title":"a","version":0}                                   | priority is required
            {"priority":"LOW","version":0}                              | title is required
            {"title":"a","priority":"LOW","version":0,"status":"OPEN"}  | status is not an accepted property
            """)
    void refusesAnInvalidReplacement(String body, String detail) throws Exception {
        assertProblem(send(put("/tasks/{id}", ID), body), 400, detail);

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/tasks/abc", "/tasks?page=x", "/tasks?size=99999999999", "/tasks?status=open",
            "/tasks?status=DONE"})
    void refusesAnInvalidAddress(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(service);
    }

    /** The message tells it apart from the length rule of the description: the parser gave up before that. */
    @Test
    void stopsReadingAnOversizedDocument() throws Exception {
        send(post("/tasks"), "{\"title\":\"a\",\"description\":\"" + "d".repeat(300_000) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The request body must be a valid JSON object"));

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"title\":5,\"priority\":\"LOW\",\"version\":0}",
            "{\"title\":true,\"priority\":\"LOW\",\"version\":0}",
            "{\"title\":\"a\",\"priority\":\"LOW\",\"version\":\"0\"}",
            "{\"title\":\"a\",\"priority\":\"LOW\",\"version\":\"\"}"})
    void refusesValuesOfTheWrongJsonType(String body) throws Exception {
        send(put("/tasks/" + ID), body).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static void assertProblem(ResultActions result, int expectedStatus, String detail) throws Exception {
        String body = result.andExpect(status().is(expectedStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).contains(detail).doesNotContain("Exception", "io.github", "tools.jackson", "java.");
    }
}
