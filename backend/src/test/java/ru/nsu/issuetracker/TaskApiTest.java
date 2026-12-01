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
import ru.nsu.issuetracker.task.entity.Task;
import ru.nsu.issuetracker.task.service.TaskReadService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
        assertError(perform(outsider, get(path(graph) + "/" + task.get("id").asString())), 403, "FORBIDDEN");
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
        doThrow(new IllegalStateException("read failed")).when(target).details(any(Task.class));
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
    }

    @Test
    void boardLoadsCollectionsInBulk() throws Exception {
        var graph = graph(user);
        var input = Map.of("title", "Task", "assigneeIds", List.of(user.toString()), "tags", List.of("backend"));
        create(graph, input);
        var statistics = entityManager.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        assertThat(perform(user, get("/api/projects/" + graph.project() + "/board")).getStatus()).isEqualTo(200);
        long oneTaskQueries = statistics.getPrepareStatementCount();
        for (int i = 0; i < 8; i++) {
            create(graph, input);
        }
        statistics.clear();
        var response = perform(user, get("/api/projects/" + graph.project() + "/board"));
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(body(response).get("tasks").size()).isEqualTo(9);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(oneTaskQueries);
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
