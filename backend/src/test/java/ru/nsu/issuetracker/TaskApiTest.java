package ru.nsu.issuetracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import ru.nsu.issuetracker.taskmanagement.entity.Task;
import ru.nsu.issuetracker.taskmanagement.service.TaskReadService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false",
        "spring.jpa.properties.hibernate.generate_statistics=true"})
class TaskApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired EntityManagerFactory entityManager;
    @MockitoSpyBean TaskReadService read;
    MockMvc mvc;
    UUID user;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE TABLE projects CASCADE");
        user = user();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void createsReadsAndListsCompleteTaskWithNormalizedFields() throws Exception {
        var graph = graph(user);
        var title = "😀".repeat(200);
        var task = create(graph, Map.of("title", " " + title + " ", "description", " Details ", "priority", "HIGH",
                "assigneeIds", List.of(user.toString()), "tags", List.of(" backend ", "database"),
                "dueDate", "2020-01-01T10:00:00Z"));
        assertThat(task.get("title").asString()).isEqualTo(title);
        assertThat(task.get("description").asString()).isEqualTo("Details");
        assertThat(task.get("columnId").asString()).isEqualTo(graph.start());
        assertThat(task.get("creator").get("id").asString()).isEqualTo(user.toString());
        assertThat(task.get("assignees").get(0).get("id").asString()).isEqualTo(user.toString());
        assertThat(task.get("assignees").get(0).size()).isEqualTo(2);
        assertThat(task.get("tags").get(0).asString()).isEqualTo("backend");
        assertThat(task.get("priority").asString()).isEqualTo("HIGH");
        assertThat(task.get("dueDate").asString()).isEqualTo("2020-01-01T10:00:00Z");
        assertThat(body(perform(user, get(path(graph) + "/" + task.get("id").asString())))).isEqualTo(task);
        var next = create(graph, Map.of("title", "Minimal"));
        assertThat(next.get("position").asInt()).isEqualTo(1);
        assertThat(next.get("priority").asString()).isEqualTo("NORMAL");
        assertThat(next.get("description").isNull()).isTrue();
        assertThat(next.get("dueDate").isNull()).isTrue();
        assertThat(next.get("assignees").isEmpty()).isTrue();
        assertThat(next.get("tags").isEmpty()).isTrue();
        var board = body(perform(user, get("/api/projects/" + graph.project() + "/board")));
        assertThat(board.get("tasks").size()).isEqualTo(2);
        var card = board.get("tasks").get(0);
        assertThat(card.get("id").asString()).isEqualTo(task.get("id").asString());
        assertThat(card.size()).isEqualTo(9);
        assertThat(card.has("description")).isFalse();
        assertThat(card.has("creator")).isFalse();
    }

    @Test
    void explicitNullsUseDefaultsAndBlankDescriptionBecomesNull() throws Exception {
        var graph = graph(user);
        var response = perform(user, post(path(graph)).contentType("application/json").content("""
                {"title":"Task","description":"  ","priority":null,"assigneeIds":null,"tags":null,"dueDate":null}
                """));
        assertThat(response.getStatus()).isEqualTo(201);
        var task = body(response);
        assertThat(task.get("priority").asString()).isEqualTo("NORMAL");
        assertThat(task.get("description").isNull()).isTrue();
        assertThat(task.get("assignees").isEmpty()).isTrue();
        assertThat(task.get("tags").isEmpty()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"+300000-01-01T00:00:00Z", "+999999999-12-31T23:59:59Z", "+10000-01-01T00:00:00Z",
            "0000-12-31T23:59:59.999999999Z", "-0001-01-01T00:00:00Z"})
    void rejectsDueDateOutsideSupportedRangeWithoutWriting(String dueDate) throws Exception {
        var graph = graph(user);
        var response = perform(user, post(path(graph)).contentType("application/json").content(
                json.writeValueAsString(Map.of("title", "Invalid deadline", "dueDate", dueDate))));
        assertError(response, 400, "VALIDATION_ERROR");
        var error = body(response).get("fieldErrors").get(0);
        assertThat(error.get("field").asString()).isEqualTo("dueDate");
        assertThat(error.get("code").asString()).isEqualTo("INVALID_FORMAT");
        for (var table : List.of("tasks", "task_assignees", "task_tags")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).isZero();
        }
    }

    static Stream<Arguments> supportedDueDates() {
        return Stream.of(
                Arguments.of("0001-01-01T00:00:00Z", "0001-01-01T00:00:00Z"),
                Arguments.of("9999-12-31T23:59:59.999999Z", "9999-12-31T23:59:59.999999Z"),
                Arguments.of("9999-12-31T23:59:59.999999999Z", "9999-12-31T23:59:59.999999Z"));
    }

    @ParameterizedTest
    @MethodSource("supportedDueDates")
    void persistsAndReadsDueDateBoundaries(String dueDate, String expected) throws Exception {
        var graph = graph(user);
        var task = create(graph, Map.of("title", "Boundary", "dueDate", dueDate));
        assertThat(task.get("dueDate").asString()).isEqualTo(expected);
        var response = perform(user, get(path(graph) + "/" + task.get("id").asString()));
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).get("dueDate").asString()).isEqualTo(expected);
        var board = body(perform(user, get("/api/projects/" + graph.project() + "/board")));
        assertThat(board.get("tasks").get(0).get("dueDate").asString()).isEqualTo(expected);
    }

    static Stream<Arguments> invalidValues() {
        return Stream.of(
                Arguments.of("{}", "title", "REQUIRED"),
                Arguments.of("{\"title\":\"   \"}", "title", "REQUIRED"),
                Arguments.of(JsonMapper.builder().build().writeValueAsString(Map.of("title", "😀".repeat(201))), "title", "TOO_LONG"),
                Arguments.of(JsonMapper.builder().build().writeValueAsString(Map.of("title", "Task", "description", "a".repeat(5001))), "description", "TOO_LONG"),
                Arguments.of("{\"title\":\"Task\",\"priority\":\"OTHER\"}", "priority", "UNSUPPORTED_VALUE"),
                Arguments.of("{\"title\":\"Task\",\"tags\":[\" one\",\"one \" ]}", "tags", "DUPLICATE"),
                Arguments.of("{\"title\":\"Task\",\"tags\":[null]}", "tags", "REQUIRED"),
                Arguments.of("{\"title\":\"Task\",\"tags\":[\" \" ]}", "tags", "REQUIRED"),
                Arguments.of(JsonMapper.builder().build().writeValueAsString(Map.of("title", "Task", "tags", List.of("a".repeat(31)))), "tags", "TOO_LONG"),
                Arguments.of(JsonMapper.builder().build().writeValueAsString(Map.of("title", "Task", "tags", java.util.stream.IntStream.range(0, 11).mapToObj(Integer::toString).toList())), "tags", "TOO_LONG"),
                Arguments.of("{\"title\":\"Task\",\"assigneeIds\":[null]}", "assigneeIds", "REQUIRED"),
                Arguments.of("{\"title\":\"Task\",\"dueDate\":\"2026-02-30T00:00:00Z\"}", "dueDate", "INVALID_FORMAT"),
                Arguments.of("{\"title\":\"Task\",\"dueDate\":\"2026-12-01\"}", "dueDate", "INVALID_FORMAT"));
    }

    @ParameterizedTest
    @MethodSource("invalidValues")
    void validatesFieldsWithoutWriting(String request, String field, String code) throws Exception {
        var graph = graph(user);
        var response = perform(user, post(path(graph)).contentType("application/json").content(request));
        assertError(response, 400, "VALIDATION_ERROR");
        assertThat(body(response).get("fieldErrors").get(0).get("field").asString()).isEqualTo(field);
        assertThat(body(response).get("fieldErrors").get(0).get("code").asString()).isEqualTo(code);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tasks", Long.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "[]", "{broken", "{} {}", "{\"title\":12}",
            "{\"title\":\"Task\",\"ownerId\":\"ignored\"}", "{\"title\":\"Task\",\"tags\":[12]}",
            "{\"title\":\"Task\",\"assigneeIds\":[\"1-1-1-1-1\"]}", "{\"title\":\"Task\",\"dueDate\":123}"})
    void rejectsMalformedRequests(String request) throws Exception {
        var graph = graph(user);
        assertError(perform(user, post(path(graph)).contentType("application/json").content(request)), 400, "INVALID_REQUEST");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tasks", Long.class)).isZero();
    }

    @Test
    void checksMembershipRoleTaskOwnershipAndAssignees() throws Exception {
        var graph = graph(user);
        var second = graph(user);
        var outsider = user();
        var task = create(graph, Map.of("title", "Private"));
        assertError(perform(outsider, get(path(graph) + "/" + task.get("id").asString())), 404, "PROJECT_NOT_FOUND");
        assertError(perform(user, get(path(second) + "/" + task.get("id").asString())), 404, "TASK_NOT_FOUND");
        assertError(perform(user, post(path(graph)).contentType("application/json").content(
                json.writeValueAsString(Map.of("title", "Task", "assigneeIds", List.of(outsider.toString()))))),
                422, "ASSIGNEE_NOT_IN_PROJECT");
        var role = UUID.randomUUID();
        jdbc.update("INSERT INTO roles VALUES (?, ?, 'Restricted', false)", role, UUID.fromString(graph.project()));
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", UUID.fromString(graph.project()), outsider, role);
        assertThat(perform(outsider, get(path(graph) + "/" + task.get("id").asString())).getStatus()).isEqualTo(200);
        assertThat(perform(outsider, get("/api/projects/" + graph.project() + "/board")).getStatus()).isEqualTo(200);
        assertError(perform(outsider, post(path(graph)).contentType("application/json").content("{\"title\":\"Denied\"}")),
                403, "FORBIDDEN");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tasks", Long.class)).isEqualTo(1);
        assertError(perform(user, post(path(graph)).contentType("application/json").content(json.writeValueAsString(
                Map.of("title", "Task", "assigneeIds", List.of(user.toString(), user.toString().toUpperCase()))))),
                400, "VALIDATION_ERROR");
    }

    @Test
    void rollsBackTaskAssigneesAndTagsWhenResponseLoadingFails() throws Exception {
        var graph = graph(user);
        TaskReadService target = AopTestUtils.getUltimateTargetObject(read);
        doThrow(new IllegalStateException("read failed")).when(target).getTaskDetails(any(Task.class));
        assertError(perform(user, post(path(graph)).contentType("application/json").content(json.writeValueAsString(
                Map.of("title", "Rollback", "assigneeIds", List.of(user.toString()), "tags", List.of("backend"))))),
                500, "INTERNAL_ERROR");
        for (var table : List.of("tasks", "task_assignees", "task_tags")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).isZero();
        }
    }

    @Test
    void concurrentCreationAppendsDistinctPositions() throws Exception {
        var graph = graph(user);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(4)) {
            var requests = new ArrayList<java.util.concurrent.Future<MockHttpServletResponse>>();
            for (int i = 0; i < 4; i++) {
                requests.add(executor.submit(() -> {
                    start.await();
                    return perform(user, post(path(graph)).contentType("application/json").content("{\"title\":\"Concurrent\"}"));
                }));
            }
            start.countDown();
            var positions = new ArrayList<Integer>();
            for (var request : requests) {
                var response = request.get(30, TimeUnit.SECONDS);
                assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
                positions.add(body(response).get("position").asInt());
            }
            assertThat(positions).containsExactlyInAnyOrder(0, 1, 2, 3);
        }
        assertThat(perform(user, get("/api/projects/" + graph.project() + "/board"))
                .getHeader("X-Board-Version")).isEqualTo("4");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?tag=backend&priority=NORMAL&sortBy=title"})
    void boardLoadsCollectionsInBulk(String query) throws Exception {
        var graph = graph(user);
        var boardPath = "/api/projects/" + graph.project() + "/board" + query;
        var input = Map.of("title", "Task", "assigneeIds", List.of(user.toString()), "tags", List.of("backend"));
        create(graph, input);
        var statistics = entityManager.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        assertThat(perform(user, get(boardPath)).getStatus()).isEqualTo(200);
        long oneTaskQueries = statistics.getPrepareStatementCount();
        for (int i = 0; i < 8; i++) {
            create(graph, input);
        }
        statistics.clear();
        var response = perform(user, get(boardPath));
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).get("tasks").size()).isEqualTo(9);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(oneTaskQueries);
    }

    @Test
    void movesAlongGraphAppendsToTargetAndPreservesDetails() throws Exception {
        var graph = graph(user);
        var first = create(graph, Map.of("title", "First", "description", "Details", "tags", List.of("backend"),
                "assigneeIds", List.of(user.toString())));
        var second = create(graph, Map.of("title", "Second"));
        assertThat(move(user, graph, second, graph.start(), graph.progress()).getStatus()).isEqualTo(200);
        var response = move(user, graph, first, graph.start(), graph.progress());
        assertThat(response.getStatus()).isEqualTo(200);
        var moved = body(response);
        assertThat(moved.get("columnId").asString()).isEqualTo(graph.progress());
        assertThat(moved.get("position").asInt()).isEqualTo(1);
        for (var field : List.of("title", "description", "priority", "tags", "assignees", "creator", "createdAt", "dueDate")) {
            assertThat(moved.get(field)).isEqualTo(first.get(field));
        }
        assertThat(java.time.Instant.parse(moved.get("updatedAt").asString()))
                .isAfterOrEqualTo(java.time.Instant.parse(first.get("updatedAt").asString()));
        var board = body(perform(user, get("/api/projects/" + graph.project() + "/board")));
        assertThat(board.get("tasks").get(0).get("id")).isEqualTo(second.get("id"));
        assertThat(board.get("tasks").get(1).get("id")).isEqualTo(first.get("id"));
        var finished = move(user, graph, first, graph.progress(), graph.done());
        assertThat(finished.getStatus()).isEqualTo(200);
        assertThat(body(finished).get("columnId").asString()).isEqualTo(graph.done());
        assertThat(body(finished).get("position").asInt()).isZero();
    }

    @Test
    void rejectedMovesAndStaleStateDoNotChangeTask() throws Exception {
        var graph = graph(user);
        var other = graph(user);
        var task = create(graph, Map.of("title", "Stable"));
        var before = row(task);
        assertError(move(user, graph, task, graph.start(), graph.done()), 422, "TRANSITION_NOT_ALLOWED");
        assertError(move(user, graph, task, graph.start(), graph.start()), 422, "TRANSITION_NOT_ALLOWED");
        assertError(move(user, graph, task, graph.start(), other.progress()), 404, "COLUMN_NOT_FOUND");
        assertError(move(user, graph, task, other.start(), graph.progress()), 404, "COLUMN_NOT_FOUND");
        assertError(move(user, other, task, other.start(), other.progress()), 404, "TASK_NOT_FOUND");
        var outsider = user();
        assertError(move(outsider, graph, task, graph.start(), graph.progress()), 404, "PROJECT_NOT_FOUND");
        var role = UUID.randomUUID();
        jdbc.update("INSERT INTO roles VALUES (?, ?, 'Restricted', false)", role, UUID.fromString(graph.project()));
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", UUID.fromString(graph.project()), outsider, role);
        assertError(move(outsider, graph, task, graph.start(), graph.progress()), 403, "FORBIDDEN");
        assertThat(row(task)).isEqualTo(before);
        assertThat(moveEventCount(task)).isZero();
        assertThat(move(user, graph, task, graph.start(), graph.progress()).getStatus()).isEqualTo(200);
        before = row(task);
        assertError(move(user, graph, task, graph.start(), other.done()), 404, "COLUMN_NOT_FOUND");
        assertError(move(user, graph, task, graph.start(), graph.done()), 409, "CONFLICT_STATE");
        assertThat(row(task)).isEqualTo(before);
        assertThat(moveEventCount(task)).isEqualTo(1);
    }

    @Test
    void concurrentMovesOfSameTaskReturnSuccessAndConflict() throws Exception {
        var graph = graph(user);
        var task = create(graph, Map.of("title", "Race"));
        var responses = race(List.of(() -> move(user, graph, task, graph.start(), graph.progress()),
                () -> move(user, graph, task, graph.start(), graph.progress())));
        assertThat(responses.stream().map(MockHttpServletResponse::getStatus).toList()).containsExactlyInAnyOrder(200, 409);
        assertError(responses.stream().filter(r -> r.getStatus() == 409).findFirst().orElseThrow(), 409, "CONFLICT_STATE");
        assertThat(perform(user, get("/api/projects/" + graph.project() + "/board"))
                .getHeader("X-Board-Version")).isEqualTo("2");
        assertThat(moveEventCount(task)).isEqualTo(1);
        assertThat(body(perform(user, get(path(graph) + "/" + task.get("id").asString()))).get("columnId").asString())
                .isEqualTo(graph.progress());
    }

    @Test
    void concurrentMovesOfDifferentTasksAppendDistinctPositions() throws Exception {
        var graph = graph(user);
        var first = create(graph, Map.of("title", "First"));
        var second = create(graph, Map.of("title", "Second"));
        var responses = race(List.of(() -> move(user, graph, first, graph.start(), graph.progress()),
                () -> move(user, graph, second, graph.start(), graph.progress())));
        var positions = new ArrayList<Integer>();
        for (var response : responses) {
            assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
            positions.add(body(response).get("position").asInt());
        }
        assertThat(positions).containsExactlyInAnyOrder(0, 1);
    }

    @Test
    void failedMoveRollsBackColumnPositionAndTimestamp() throws Exception {
        var graph = graph(user);
        var task = create(graph, Map.of("title", "Rollback"));
        var before = row(task);
        TaskReadService target = AopTestUtils.getUltimateTargetObject(read);
        doThrow(new IllegalStateException("read failed")).when(target).getTaskDetails(any(Task.class));
        assertError(move(user, graph, task, graph.start(), graph.progress()), 500, "INTERNAL_ERROR");
        assertThat(row(task)).isEqualTo(before);
        assertThat(moveEventCount(task)).isZero();
    }

    @Test
    void validatesMovePayloadAndRequiresSessionAndCsrf() throws Exception {
        var graph = graph(user);
        var task = create(graph, Map.of("title", "Validate"));
        var endpoint = path(graph) + "/" + task.get("id").asString() + "/move";
        var before = row(task);
        assertError(perform(user, post(endpoint).contentType("application/json").content("{}")), 400, "VALIDATION_ERROR");
        assertError(perform(user, post(endpoint).contentType("application/json").content(json.writeValueAsString(
                Map.of("expectedColumnId", "1-1-1-1-1", "targetColumnId", graph.progress())))), 400, "INVALID_REQUEST");
        var payload = json.writeValueAsString(Map.of("expectedColumnId", graph.start(), "targetColumnId", graph.progress()));
        assertError(mvc.perform(post(endpoint).contentType("application/json").content(payload)).andReturn().getResponse(),
                401, "UNAUTHORIZED");
        assertError(mvc.perform(post(endpoint).with(authentication(
                        UsernamePasswordAuthenticationToken.authenticated(user, null, List.of())))
                        .contentType("application/json").content(payload)).andReturn().getResponse(), 403, "CSRF_INVALID");
        assertThat(row(task)).isEqualTo(before);
        assertThat(moveEventCount(task)).isZero();
    }

    @Test
    void catalogReusesColorsAndSeparatesProjects() throws Exception {
        var graph = graph(user);
        var url = "/api/projects/" + graph.project() + "/tags";
        create(graph, Map.of("title", "One", "tags", List.of(" backend ")));
        var first = body(perform(user, get(url))).get("items");
        assertThat(first.size()).isOne();
        assertThat(first.get(0).get("name").asString()).isEqualTo("backend");
        assertThat(first.get(0).get("color").asString()).matches("#[0-9A-F]{6}");
        create(graph, Map.of("title", "Two", "tags", List.of("backend")));
        assertThat(body(perform(user, get(url))).get("items")).isEqualTo(first);
        assertError(perform(user(), get(url)), 404, "PROJECT_NOT_FOUND");
        var other = graph(user);
        assertThat(body(perform(user, get("/api/projects/" + other.project() + "/tags"))).get("items").isEmpty()).isTrue();
    }

    @Test
    void patchesSelectedFieldsAndClearsNullableValues() throws Exception {
        var graph = graph(user);
        var task = create(graph, Map.of("title", "One", "description", "Details", "tags", List.of("api"),
                "assigneeIds", List.of(user), "dueDate", "2026-01-01T10:00:00Z"));
        var url = path(graph) + "/" + task.get("id").asString();
        var response = perform(user, patch(url).contentType("application/json").content("""
                {"title":" Two ","priority":"HIGH","description":null,"assigneeIds":null,"dueDate":null}
                """));
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        var saved = body(response);
        assertThat(saved.get("title").asString()).isEqualTo("Two");
        assertThat(saved.get("priority").asString()).isEqualTo("HIGH");
        assertThat(saved.get("description").isNull()).isTrue();
        assertThat(saved.get("dueDate").isNull()).isTrue();
        assertThat(saved.get("assignees").isEmpty()).isTrue();
        assertThat(saved.get("tags")).isEqualTo(task.get("tags"));
        assertThat(saved.get("updatedAt")).isNotEqualTo(task.get("updatedAt"));
        assertThat(body(perform(user, get(url)))).isEqualTo(saved);
        assertError(update(url, Map.of("title", "Old", "expectedUpdatedAt", task.get("updatedAt"))), 409, "CONFLICT_STATE");
        assertError(update(url, Map.of("assigneeIds", List.of(user()))), 422, "ASSIGNEE_NOT_IN_PROJECT");
        assertError(update(url, Map.of("columnId", graph.progress())), 400, "INVALID_REQUEST");
        assertThat(perform(user, get("/api/projects/" + graph.project() + "/board"))
                .getHeader("X-Board-Version")).isEqualTo("2");
        assertThat(body(perform(user, get(url)))).isEqualTo(saved);
        var deadline = "2027-01-03T10:00:00Z";
        var changed = body(update(url, Map.of("description", " Revised ", "dueDate", deadline)));
        assertThat(changed.get("description").asString()).isEqualTo("Revised");
        assertThat(changed.get("dueDate").asString()).isEqualTo(deadline);
        assertThat(body(perform(user, get(url)))).isEqualTo(changed);
    }

    private MockHttpServletResponse update(String url, Map<String, ?> input) throws Exception {
        return perform(user, patch(url).contentType("application/json").content(json.writeValueAsString(input)));
    }

    @Test
    void reordersBothWaysAndClosesGapsAfterMovingBetweenColumns() throws Exception {
        var graph = graph(user);
        var first = create(graph, Map.of("title", "A"));
        var second = create(graph, Map.of("title", "B"));
        var third = create(graph, Map.of("title", "C"));
        var url = path(graph) + "/" + third.get("id").asString();
        var outOfRange = update(url, Map.of("position", 3));
        assertError(outOfRange, 400, "VALIDATION_ERROR");
        assertThat(body(outOfRange).get("fieldErrors").get(0).get("field").asString()).isEqualTo("position");
        assertError(update(url, Map.of("position", -1)), 400, "VALIDATION_ERROR");
        assertError(update(url, Map.of("position", 0.5)), 400, "INVALID_REQUEST");
        var moved = update(url, Map.of("position", 0, "title", "New"));
        assertThat(moved.getStatus()).as(moved.getContentAsString()).isEqualTo(200);
        assertThat(body(moved).get("position").asInt()).isZero();
        assertThat(orderedTitles(graph)).containsExactly("New", "A", "B");
        assertThat(row(first).get("position")).isEqualTo(1);
        assertThat(row(second).get("position")).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM activity_events WHERE project_id = ? AND event_type = 'TASK_UPDATED'
                """, Long.class, UUID.fromString(graph.project()))).isEqualTo(3);
        assertError(update(path(graph) + "/" + first.get("id").asString(),
                Map.of("title", "Stale", "expectedUpdatedAt", first.get("updatedAt"))), 409, "CONFLICT_STATE");
        assertThat(update(url, Map.of("position", 2)).getStatus()).isEqualTo(200);
        assertThat(orderedTitles(graph)).containsExactly("A", "B", "New");
        assertThat(move(user, graph, second, graph.start(), graph.progress()).getStatus()).isEqualTo(200);
        assertThat(orderedTitles(graph)).containsExactly("A", "New");
        assertThat(row(third).get("position")).isEqualTo(1);
    }

    private List<String> orderedTitles(Graph graph) {
        return jdbc.queryForList("SELECT title FROM tasks WHERE column_id = ? ORDER BY position",
                String.class, UUID.fromString(graph.start()));
    }

    @Test
    void twoEditorsCannotCommitTheSameVersion() throws Exception {
        var graph = graph(user);
        var other = user();
        jdbc.update("""
                INSERT INTO project_members (project_id, user_id, role_id)
                SELECT project_id, ?, role_id FROM project_members WHERE project_id = ? AND user_id = ?
                """, other, UUID.fromString(graph.project()), user);
        var task = create(graph, Map.of("title", "Original"));
        var url = path(graph) + "/" + task.get("id").asString();
        var version = task.get("updatedAt").asString();
        var responses = race(List.of(
                () -> update(url, Map.of("title", "First", "expectedUpdatedAt", version)),
                () -> perform(other, patch(url).contentType("application/json").content(
                        json.writeValueAsString(Map.of("title", "Second", "expectedUpdatedAt", version))))));
        assertThat(responses).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 409);
        int winner = responses.get(0).getStatus() == 200 ? 0 : 1;
        assertError(responses.get(1 - winner), 409, "CONFLICT_STATE");
        assertThat(body(perform(user, get(url)))).isEqualTo(body(responses.get(winner)));
        assertThat(jdbc.queryForList("""
                SELECT actor_id FROM activity_events WHERE task_id = ? AND event_type = 'TASK_UPDATED'
                """, UUID.class, UUID.fromString(task.get("id").asString()))).containsExactly(winner == 0 ? user : other);
    }

    @Test
    void rejectsForeignTasksAndDuplicateTagsWithoutChangingTheCatalog() throws Exception {
        var graph = graph(user);
        var other = graph(user);
        var task = create(graph, Map.of("title", "Original"));
        var suffix = "/" + task.get("id").asString();
        assertError(update(path(other) + suffix, Map.of("title", "Foreign")), 404, "TASK_NOT_FOUND");
        assertError(update(path(graph) + suffix, Map.of("tags", List.of(Map.of("projectId", other.project(),
                "name", "api")))), 400, "INVALID_REQUEST");
        assertError(update(path(graph) + suffix, Map.of("tags", List.of("api", " api "))), 400, "VALIDATION_ERROR");
        assertThat(body(perform(user, get(path(graph) + suffix)))).isEqualTo(task);
        assertThat(body(perform(user, get("/api/projects/" + graph.project() + "/tags"))).get("items").isEmpty()).isTrue();
    }

    @Test
    void deletesTaskAndScopedRulesButKeepsSnapshotsAndClosesPositionGap() throws Exception {
        var graph = graph(user);
        var project = UUID.fromString(graph.project());
        var actor = user();
        var role = UUID.randomUUID();
        jdbc.update("INSERT INTO roles VALUES (?, ?, 'Restricted', false)", role, project);
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, actor, role);
        var task = create(graph, Map.of("title", "Removed", "tags", List.of("tag"), "assigneeIds", List.of(actor)));
        var id = UUID.fromString(task.get("id").asString());
        var url = path(graph) + "/" + id;
        var next = create(graph, Map.of("title", "Next"));
        assertThat(perform(user, post(url + "/comments").contentType("application/json")
                .content("{\"text\":\"Note\"}")).getStatus()).isEqualTo(201);
        assertError(perform(user, delete(path(graph(user)) + "/" + id)), 404, "TASK_NOT_FOUND");
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'DELETE_TASK', 'TASK', ?, ARRAY[?])", role, id, user);
        assertError(perform(actor, delete(url)), 403, "FORBIDDEN");
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'DELETE_TASK', 'COLUMN', ?, ARRAY[?])",
                role, UUID.fromString(graph.start()), actor);
        assertThat(perform(actor, delete(url)).getStatus()).isEqualTo(204);
        assertError(perform(user, get(url)), 404, "TASK_NOT_FOUND");
        for (var table : List.of("task_assignees", "task_tags", "task_comments")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE task_id = ?", Long.class, id)).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE scope_id = ?", Long.class, id)).isZero();
        assertThat(jdbc.queryForList("SELECT event_type FROM activity_events WHERE task_id = ?", String.class, id))
                .containsExactlyInAnyOrder("TASK_CREATED", "COMMENT_ADDED", "TASK_DELETED");
        assertThat(jdbc.queryForObject("SELECT object_name FROM activity_events WHERE task_id = ? AND event_type = 'TASK_DELETED'",
                String.class, id)).isEqualTo("Removed");
        assertThat(row(next).get("position")).isEqualTo(0);
        assertThat(perform(user, get("/api/projects/" + graph.project() + "/board"))
                .getHeader("X-Board-Version")).isEqualTo("4");
    }

    private long moveEventCount(JsonNode task) {
        return jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE task_id = ? AND event_type = 'TASK_MOVED'",
                Long.class, UUID.fromString(task.get("id").asString()));
    }

    private MockHttpServletResponse move(UUID actor, Graph graph, JsonNode task, String expected, String target) throws Exception {
        return perform(actor, post(path(graph) + "/" + task.get("id").asString() + "/move")
                .contentType("application/json").content(json.writeValueAsString(
                        Map.of("expectedColumnId", expected, "targetColumnId", target))));
    }

    private Map<String, Object> row(JsonNode task) {
        return jdbc.queryForMap("SELECT column_id, position, updated_at FROM tasks WHERE id = ?",
                UUID.fromString(task.get("id").asString()));
    }

    private List<MockHttpServletResponse> race(List<java.util.concurrent.Callable<MockHttpServletResponse>> actions) throws Exception {
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(actions.size())) {
            var requests = new ArrayList<java.util.concurrent.Future<MockHttpServletResponse>>();
            for (var action : actions) {
                requests.add(executor.submit(() -> {
                    start.await();
                    return action.call();
                }));
            }
            start.countDown();
            var responses = new ArrayList<MockHttpServletResponse>();
            for (var request : requests) {
                responses.add(request.get(30, TimeUnit.SECONDS));
            }
            return responses;
        }
    }

    private UUID user() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Member')", id);
        return id;
    }

    private Graph graph(UUID owner) throws Exception {
        var response = perform(owner, post("/api/projects").contentType("application/json").content("{\"name\":\"Tasks\"}"));
        assertThat(response.getStatus()).isEqualTo(201);
        var id = body(response).get("id").asString();
        var workflow = body(perform(owner, get("/api/projects/" + id + "/board"))).get("workflow");
        return new Graph(id, workflow.get("columns").get(0).get("id").asString(),
                workflow.get("columns").get(1).get("id").asString(), workflow.get("columns").get(2).get("id").asString());
    }

    private JsonNode create(Graph graph, Map<String, ?> input) throws Exception {
        var response = perform(user, post(path(graph)).contentType("application/json").content(json.writeValueAsString(input)));
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
        var task = body(response);
        assertThat(response.getHeader("Location")).isEqualTo(path(graph) + "/" + task.get("id").asString());
        return task;
    }

    private MockHttpServletResponse perform(UUID actor, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(authentication(UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of())))
                .with(csrf().asHeader())).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void assertError(MockHttpServletResponse response, int status, String code) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        assertThat(body(response).get("code").asString()).isEqualTo(code);
    }

    private String path(Graph graph) { return "/api/projects/" + graph.project() + "/tasks"; }
    private record Graph(String project, String start, String progress, String done) { }
}
