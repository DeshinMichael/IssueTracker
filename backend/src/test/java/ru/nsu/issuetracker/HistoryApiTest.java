package ru.nsu.issuetracker;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.web.context.WebApplicationContext;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.recording.repository.HistoryRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
class HistoryApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired HistoryWriter history;
    @MockitoSpyBean HistoryRepository events;
    MockMvc mvc;
    UUID user;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE TABLE projects CASCADE");
        jdbc.execute("TRUNCATE TABLE activity_events");
        user = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Author')", user);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void recordsOneProjectEventWithSessionAuthorAndNormalizedFields() throws Exception {
        var before = Instant.now();
        var project = project();
        var saved = jdbc.queryForMap("SELECT * FROM activity_events WHERE project_id = ?", project);
        assertThat(saved.get("actor_id")).isEqualTo(user);
        assertThat(saved.get("actor_name")).isEqualTo("Author");
        assertThat(saved.get("event_type")).isEqualTo("PROJECT_CREATED");
        assertThat(saved.get("object_id")).isEqualTo(project);
        assertThat(saved.get("object_name")).isEqualTo("Project");
        assertThat(saved.get("task_id")).isNull();
        assertThat(((java.sql.Timestamp) saved.get("occurred_at")).toInstant()).isBetween(before, Instant.now());
        var changes = json.readTree(saved.get("changes").toString());
        assertThat(changes.size()).isEqualTo(2);
        assertChange(changes, "name", null, "Project");
        assertChange(changes, "description", null, "Details");
    }

    @Test
    void recordsOneProjectUpdateWithOnlyTheChangedSettings() throws Exception {
        var project = project();
        var url = "/api/projects/" + project;
        var update = "{\"name\":\" Renamed \",\"description\":null}";
        for (int i = 0; i < 2; i++) {
            assertThat(perform(user, patch(url).contentType("application/json").content(update)).getStatus()).isEqualTo(200);
        }
        var page = readHistory(user, url + "/history?eventType=PROJECT_UPDATED");
        assertThat(page.get("total").asInt()).isOne();
        var event = page.at("/items/0");
        assertThat(event.at("/actor/id").asString()).isEqualTo(user.toString());
        assertThat(event.get("objectId").asString()).isEqualTo(project.toString());
        assertThat(event.get("objectName").asString()).isEqualTo("Renamed");
        assertThat(event.get("taskId").isNull()).isTrue();
        assertThat(event.get("changes").size()).isEqualTo(2);
        var changes = json.readTree(jdbc.queryForObject("""
                SELECT changes::text FROM activity_events WHERE project_id = ? AND event_type = 'PROJECT_UPDATED'
                """, String.class, project));
        assertChange(changes, "name", "Project", "Renamed");
        assertChange(changes, "description", "Details", null);

        assertThat(perform(user, patch(url).contentType("application/json")
                .content("{\"name\":\"Renamed\",\"description\":\" New \"}")).getStatus()).isEqualTo(200);
        var latest = readHistory(user, url + "/history?eventType=PROJECT_UPDATED").at("/items/0/changes");
        assertThat(latest.size()).isOne();
        assertThat(latest.at("/0/field").asString()).isEqualTo("description");
        assertThat(latest.at("/0/newValue").asString()).isEqualTo("New");
        assertThat(readHistory(user, url + "/history?eventType=PROJECT_CREATED")
                .at("/items/0/objectName").asString()).isEqualTo("Project");
    }

    @Test
    void failedProjectUpdateHistoryRollsBackSettingsAndBoardVersion() throws Exception {
        var project = project();
        failHistory(true);
        var response = perform(user, patch("/api/projects/" + project).contentType("application/json")
                .content("{\"name\":\"New\",\"description\":null}"));
        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(jdbc.queryForMap("SELECT name, description, board_version FROM projects WHERE id = ?", project))
                .containsEntry("name", "Project").containsEntry("description", "Details").containsEntry("board_version", 0L);
        assertThat(count(project)).isOne();
    }

    @Test
    void snapshotsAllSavedTaskFieldsAndPreservesThemAfterSourceDeletion() throws Exception {
        var project = project();
        var response = task(project, Map.of("title", " Task ", "description", " Details ", "priority", "HIGH",
                "assigneeIds", List.of(user), "tags", List.of(" backend "), "dueDate", "2026-12-01T10:00:00Z"));
        assertThat(response.getStatus()).isEqualTo(201);
        var task = UUID.fromString(body(response).get("id").asString());
        var saved = jdbc.queryForMap("SELECT * FROM activity_events WHERE task_id = ?", task);
        assertThat(saved.get("event_type")).isEqualTo("TASK_CREATED");
        assertThat(saved.get("object_id")).isEqualTo(task);
        assertThat(saved.get("object_name")).isEqualTo("Task");
        assertThat(saved.get("actor_id")).isEqualTo(user);
        var changes = json.readTree(saved.get("changes").toString());
        assertThat(changes.size()).isEqualTo(7);
        assertChange(changes, "title", null, "Task");
        assertChange(changes, "description", null, "Details");
        assertChange(changes, "priority", null, "HIGH");
        assertChange(changes, "assignees", null, List.of(Map.of("id", user, "name", "Author")));
        assertChange(changes, "tags", null, List.of("backend"));
        assertChange(changes, "dueDate", null, "2026-12-01T10:00:00Z");
        var columnId = UUID.fromString(body(response).get("columnId").asString());
        var columnName = jdbc.queryForObject("SELECT name FROM workflow_columns WHERE id = ?", String.class, columnId);
        assertChange(changes, "column", null, Map.of("id", columnId, "name", columnName));
        jdbc.update("UPDATE users SET display_name = 'Renamed' WHERE id = ?", user);
        jdbc.update("UPDATE tasks SET title = 'Renamed' WHERE id = ?", task);
        jdbc.update("UPDATE workflow_columns SET name = 'Renamed' WHERE id = ?", columnId);
        jdbc.update("DELETE FROM tasks WHERE id = ?", task);
        jdbc.execute("TRUNCATE TABLE projects CASCADE");
        jdbc.update("DELETE FROM users WHERE id = ?", user);
        assertThat(jdbc.queryForMap("SELECT * FROM activity_events WHERE task_id = ?", task)).isEqualTo(saved);
        assertThat(count(project)).isEqualTo(2);
    }

    @Test
    void recordsSavedDefaultsWithoutInventingPriorValues() throws Exception {
        var project = project();
        var response = task(project, Map.of("title", "Minimal"));
        assertThat(response.getStatus()).isEqualTo(201);
        var changes = json.readTree(jdbc.queryForObject(
                "SELECT changes::text FROM activity_events WHERE task_id = ?", String.class,
                UUID.fromString(body(response).get("id").asString())));
        assertChange(changes, "description", null, null);
        assertChange(changes, "priority", null, "NORMAL");
        assertChange(changes, "dueDate", null, null);
        assertChange(changes, "assignees", null, List.of());
        assertChange(changes, "tags", null, List.of());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void failedHistoryRollsBackEntireProjectCreation(boolean afterInsert) throws Exception {
        failHistory(afterInsert);
        var response = perform(user, post("/api/projects").contentType("application/json").content("{\"name\":\"Failed\"}"));
        assertThat(response.getStatus()).isEqualTo(500);
        for (var table : List.of("projects", "workflows", "workflow_columns", "transitions", "roles", "project_members", "activity_events")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).as(table).isZero();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void failedHistoryRollsBackTaskAndItsCollections(boolean afterInsert) throws Exception {
        var project = project();
        failHistory(afterInsert);
        var response = task(project, Map.of("title", "Failed", "assigneeIds", List.of(user), "tags", List.of("backend")));
        assertThat(response.getStatus()).isEqualTo(500);
        for (var table : List.of("tasks", "task_assignees", "task_tags", "project_tags")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).as(table).isZero();
        }
        assertThat(count(project)).isEqualTo(1);
    }

    @Test
    void rejectedCreationsProduceNoSuccessEvents() throws Exception {
        var invalid = perform(user, post("/api/projects").contentType("application/json").content("{\"name\":\" \"}"));
        assertThat(invalid.getStatus()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activity_events", Long.class)).isZero();
        var project = project();
        assertThat(task(project, Map.of("title", " ")).getStatus()).isEqualTo(400);
        assertThat(task(project, Map.of("title", "Invalid", "assigneeIds", List.of(UUID.randomUUID()))).getStatus()).isEqualTo(422);
        var outsider = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Outsider')", outsider);
        assertThat(perform(outsider, post(path(project)).contentType("application/json")
                .content("{\"title\":\"Denied\"}")).getStatus()).isEqualTo(404);
        assertThat(count(project)).isEqualTo(1);
    }

    @Test
    void writerRequiresExistingTransaction() {
        assertThatThrownBy(() -> history.record(EventType.PROJECT_CREATED, UUID.randomUUID(), UUID.randomUUID(),
                "Project", null, List.of())).isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void moveSnapshotsBothColumnsAndTheActualMover() throws Exception {
        var project = project();
        var task = UUID.fromString(body(task(project, Map.of("title", "Moved task"))).get("id").asString());
        var columns = columns(project);
        var mover = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Mover')", mover);
        jdbc.update("INSERT INTO project_members (project_id, user_id, role_id) SELECT ?, ?, role_id FROM project_members WHERE project_id = ? AND user_id = ?",
                project, mover, project, user);
        var before = Instant.now();
        assertThat(move(mover, project, task, columns).getStatus()).isEqualTo(200);
        var saved = jdbc.queryForMap("SELECT * FROM activity_events WHERE task_id = ? AND event_type = 'TASK_MOVED'", task);
        assertThat(saved.get("actor_id")).isEqualTo(mover);
        assertThat(saved.get("actor_name")).isEqualTo("Mover");
        assertThat(saved.get("object_id")).isEqualTo(task);
        assertThat(saved.get("object_name")).isEqualTo("Moved task");
        assertThat(((java.sql.Timestamp) saved.get("occurred_at")).toInstant()).isBetween(before, Instant.now());
        var changes = json.readTree(saved.get("changes").toString());
        assertThat(changes.size()).isEqualTo(1);
        assertChange(changes, "column", columns.get(0), columns.get(1));
        jdbc.update("UPDATE workflow_columns SET name = 'Changed' WHERE id = ?", columns.get(0).get("id"));
        jdbc.update("UPDATE workflow_columns SET name = 'Changed' WHERE id = ?", columns.get(1).get("id"));
        jdbc.update("UPDATE users SET display_name = 'Changed' WHERE id = ?", mover);
        jdbc.update("UPDATE tasks SET title = 'Changed' WHERE id = ?", task);
        jdbc.update("DELETE FROM tasks WHERE id = ?", task);
        assertThat(jdbc.queryForMap("SELECT * FROM activity_events WHERE task_id = ? AND event_type = 'TASK_MOVED'", task))
                .isEqualTo(saved);
        assertThat(count(project)).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void failedHistoryRollsBackMoveAndEvent(boolean afterInsert) throws Exception {
        var project = project();
        var task = UUID.fromString(body(task(project, Map.of("title", "Stable"))).get("id").asString());
        var columns = columns(project);
        var before = jdbc.queryForMap("SELECT column_id, position, updated_at FROM tasks WHERE id = ?", task);
        failHistory(afterInsert);
        assertThat(move(user, project, task, columns).getStatus()).isEqualTo(500);
        assertThat(jdbc.queryForMap("SELECT column_id, position, updated_at FROM tasks WHERE id = ?", task)).isEqualTo(before);
        assertThat(count(project)).isEqualTo(2);
    }

    @Test
    void recordsOnlyChangedFieldsAndKeepsAssigneeSnapshots() throws Exception {
        var project = project();
        var original = body(task(project, Map.of("title", "Before")));
        var id = UUID.fromString(original.get("id").asString());
        var data = Map.of("title", "After", "tags", List.of(" api "), "assigneeIds", List.of(user), "priority", "NORMAL");
        var response = perform(user, patch(path(project) + "/" + id).contentType("application/json")
                .content(json.writeValueAsString(data)));
        assertThat(response.getStatus()).isEqualTo(200);
        var changes = json.readTree(jdbc.queryForObject("""
                SELECT changes FROM activity_events WHERE event_type = 'TASK_UPDATED' AND task_id = ?
                """, String.class, id));
        assertThat(changes.size()).isEqualTo(3);
        assertChange(changes, "title", "Before", "After");
        assertChange(changes, "tags", List.of(), List.of("api"));
        assertChange(changes, "assignees", List.of(), List.of(Map.of("id", user, "name", "Author")));
    }

    @Test
    void failedUpdateHistoryRollsBackReorderingTagsAndDetails() throws Exception {
        var project = project();
        task(project, Map.of("title", "First"));
        var last = body(task(project, Map.of("title", "Last")));
        var before = jdbc.queryForList("SELECT * FROM tasks ORDER BY position");
        var eventsBefore = count(project);
        var lastId = UUID.fromString(last.get("id").asString());
        HistoryRepository target = AopTestUtils.getUltimateTargetObject(events);
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("History failed");
        }).when(target).append(argThat(event -> lastId.equals(event.taskId())));
        var response = perform(user, patch(path(project) + "/" + last.get("id").asString())
                .contentType("application/json").content("""
                        {"title":"Edited","position":0,"tags":["api"]}
                        """));
        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(jdbc.queryForList("SELECT * FROM tasks ORDER BY position")).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM project_tags", Long.class)).isZero();
        assertThat(count(project)).isEqualTo(eventsBefore);
    }

    private List<Map<String, Object>> columns(UUID project) {
        return jdbc.queryForList("""
                SELECT c.id, c.name FROM workflow_columns c JOIN workflows w ON w.id = c.workflow_id
                WHERE w.project_id = ? ORDER BY c.position
                """, project);
    }

    private MockHttpServletResponse move(UUID actor, UUID project, UUID task, List<Map<String, Object>> columns)
            throws Exception {
        return perform(actor, post(path(project) + "/" + task + "/move").contentType("application/json")
                .content(json.writeValueAsString(Map.of("expectedColumnId", columns.get(0).get("id"),
                        "targetColumnId", columns.get(1).get("id")))));
    }

    private void failHistory(boolean afterInsert) {
        HistoryRepository target = AopTestUtils.getUltimateTargetObject(events);
        doAnswer(invocation -> {
            if (afterInsert) {
                invocation.callRealMethod();
            }
            throw new IllegalStateException("History failed");
        }).when(target).append(any());
    }

    private void assertChange(JsonNode changes, String field, Object beforeValue, Object afterValue) {
        for (var change : changes) {
            if (field.equals(change.get("field").asString())) {
                assertThat(change.get("beforeValue")).isEqualTo(json.valueToTree(beforeValue));
                assertThat(change.get("afterValue")).isEqualTo(json.valueToTree(afterValue));
                return;
            }
        }
        throw new AssertionError("Missing field " + field);
    }

    @Test
    void taskHistoryIncludesCommentsAndOnlyTheRequestedTask() throws Exception {
        var project = project();
        var task = body(task(project, Map.of("title", "First"))).get("id").asString();
        task(project, Map.of("title", "Second"));
        var url = path(project) + "/" + task;
        var comment = perform(user, post(url + "/comments").contentType("application/json")
                .content(json.writeValueAsString(Map.of("text", "Feedback"))));
        assertThat(comment.getStatus()).isEqualTo(201);
        var page = readHistory(member(project), url + "/history?limit=1");
        assertThat(page.get("total").asInt()).isEqualTo(2);
        assertThat(page.get("items").size()).isOne();
        var item = page.at("/items/0");
        assertThat(item.get("eventType").asString()).isEqualTo("COMMENT_ADDED");
        assertThat(item.get("objectId")).isEqualTo(body(comment).get("id"));
        assertThat(item.get("objectName").asString()).isEqualTo("Feedback");
        assertThat(item.get("taskId").asString()).isEqualTo(task);
        assertThat(item.at("/actor/id").asString()).isEqualTo(user.toString());
        assertThat(item.at("/actor/name").asString()).isEqualTo("Author");
        assertThat(Instant.parse(item.get("createdAt").asString())).isNotNull();
        assertThat(item.at("/changes/0/oldValue").isNull()).isTrue();
        assertThat(item.at("/changes/0/newValue").asString()).isEqualTo("Feedback");
        var next = readHistory(user, url + "/history?offset=1");
        assertThat(next.at("/items/0/eventType").asString()).isEqualTo("TASK_CREATED");
        historyError(user, url + "/history?limit=101", 400, "INVALID_REQUEST");
        historyError(user, url + "/history?eventType=TASK_CREATED", 400, "INVALID_REQUEST");
        historyError(UUID.randomUUID(), url + "/history", 404, "PROJECT_NOT_FOUND");
        historyError(user, path(project()) + "/" + task + "/history", 404, "TASK_NOT_FOUND");
    }

    @Test
    void projectHistoryKeepsSnapshotsAfterRemovingTheActorAndDeletingTheTask() throws Exception {
        var project = project();
        var base = "/api/projects/" + project;
        var task = UUID.fromString(body(task(project, Map.of("title", "Original"))).get("id").asString());
        var mover = member(project);
        jdbc.update("""
                INSERT INTO permission_rules (role_id, action, scope_type, scope_id)
                SELECT role_id, 'MOVE_TASK', 'PROJECT', project_id FROM project_members
                WHERE project_id = ? AND user_id = ?
                """, project, mover);
        var columns = columns(project);
        assertThat(move(mover, project, task, columns).getStatus()).isEqualTo(200);
        var activity = base + "/members/" + mover + "/activity";
        var event = readHistory(user, activity).at("/items/0");
        var time = event.get("createdAt").asString();
        assertThat(event.get("eventType").asString()).isEqualTo("TASK_MOVED");
        assertThat(event.at("/changes/0/field").asString()).isEqualTo("columnId");
        assertThat(event.at("/changes/0/oldValue/name").asString()).isEqualTo(columns.get(0).get("name"));
        assertThat(event.at("/changes/0/newValue/name").asString()).isEqualTo(columns.get(1).get("name"));
        assertThat(perform(user, delete(base + "/members/" + mover)).getStatus()).isEqualTo(204);
        assertThat(perform(user, delete(path(project) + "/" + task)).getStatus()).isEqualTo(204);
        jdbc.update("UPDATE users SET display_name = 'Changed' WHERE id = ?", mover);
        historyError(user, activity, 404, "MEMBER_NOT_FOUND");
        historyError(user, path(project) + "/" + task + "/history", 404, "TASK_NOT_FOUND");
        var query = base + "/history?eventType=TASK_MOVED,TASK_CREATED&actorId=" + mover;
        var page = readHistory(user, query + "&from=" + time + "&to=" + time);
        assertThat(page.get("total").asInt()).isOne();
        assertThat(page.at("/items/0")).isEqualTo(event);
        assertThat(readHistory(user, query).get("total").asInt()).isOne();
        var deleted = readHistory(user, base + "/history?eventType=TASK_DELETED").at("/items/0");
        assertThat(deleted.get("taskId").asString()).isEqualTo(task.toString());
        assertThat(deleted.get("objectName").asString()).isEqualTo("Original");
    }

    @ParameterizedTest
    @ValueSource(strings = {"limit=0", "limit=abc", "offset=-1", "limit=1&limit=2", "unknown=0",
            "eventType=UNKNOWN", "eventType=TASK_MOVED,", "actorId=1-2-3-4-5", "from=yesterday",
            "to=0000-01-01T00:00:00Z", "from=2026-12-01T12:00:00-03:00",
            "from=2026-12-02T00:00:00Z&to=2026-12-01T00:00:00Z"})
    void rejectsMalformedHistoryFilters(String query) throws Exception {
        historyError(user, "/api/projects/" + project() + "/history?" + query, 400, "INVALID_REQUEST");
    }

    private UUID member(UUID project) {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Member')", id);
        jdbc.update("""
                INSERT INTO project_members (project_id, user_id, role_id)
                SELECT project_id, ?, id FROM roles WHERE project_id = ? AND is_system AND NOT has_all_permissions
                """, id, project);
        return id;
    }

    private JsonNode readHistory(UUID actor, String url) throws Exception {
        var response = perform(actor, get(url));
        assertThat(response.getStatus()).isEqualTo(200);
        return body(response);
    }

    private void historyError(UUID actor, String url, int status, String code) throws Exception {
        var response = perform(actor, get(url));
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(body(response).get("code").asString()).isEqualTo(code);
    }

    private UUID project() throws Exception {
        var response = perform(user, post("/api/projects").contentType("application/json")
                .content("{\"name\":\" Project \",\"description\":\" Details \"}"));
        assertThat(response.getStatus()).isEqualTo(201);
        return UUID.fromString(body(response).get("id").asString());
    }

    private MockHttpServletResponse task(UUID project, Map<String, ?> fields) throws Exception {
        return perform(user, post(path(project)).contentType("application/json").content(json.writeValueAsString(fields)));
    }

    private long count(UUID project) {
        return jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ?", Long.class, project);
    }

    private MockHttpServletResponse perform(UUID actor, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(authentication(UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of())))
                .with(csrf().asHeader())).andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private String path(UUID project) { return "/api/projects/" + project + "/tasks"; }
}
