package ru.nsu.issuetracker;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
class WorkflowApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    MockMvc mvc;
    UUID admin;
    UUID member;
    UUID project;
    UUID memberRole;
    String path;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        admin = user();
        member = user();
        var created = createProject(admin);
        project = UUID.fromString(created.get("id").asString());
        path = "/api/projects/" + project;
        memberRole = jdbc.queryForObject("SELECT id FROM roles WHERE project_id = ? AND name = 'Участник'",
                UUID.class, project);
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, member, memberRole);
    }

    @Test
    void readsTheBoardGraphOnlyForProjectMembers() throws Exception {
        var graph = request(member, get(path + "/workflow"), 200);
        var board = request(admin, get(path + "/board"), 200).get("workflow");
        assertThat(graph.get("projectId").asString()).isEqualTo(project.toString());
        assertThat(graph.get("columns")).isEqualTo(board.get("columns"));
        assertThat(graph.get("transitions")).isEqualTo(board.get("transitions"));
        assertThat(graph.get("startColumnId")).isEqualTo(board.get("startColumnId"));
        request(user(), get(path + "/workflow"), 404);
    }

    @Test
    void reordersColumnsAndCreatesTasksInTheNewStart() throws Exception {
        var url = path + "/workflow/columns";
        send(member, post(url), Map.of("name", "Review"), 403);
        var added = send(admin, post(url), Map.of("name", " Review ", "position", 1), 201);
        var id = added.get("id").asString();
        assertThat(added.get("name").asString()).isEqualTo("Review");
        send(admin, post(url), Map.of("name", "review"), 409);
        send(admin, patch(url + "/" + id), Map.of("position", 4), 400);
        send(admin, patch(url + "/" + id), Map.of("name", "Check", "position", 0), 200);
        var graph = send(admin, patch(path + "/workflow/start-column"), Map.of("startColumnId", id), 200);
        assertThat(graph.get("columns").get(0).get("name").asString()).isEqualTo("Check");
        for (int i = 0; i < 4; i++) {
            assertThat(graph.get("columns").get(i).get("position").asInt()).isEqualTo(i);
        }
        var task = send(admin, post(path + "/tasks"), Map.of("title", "Test"), 201);
        assertThat(task.get("columnId").asString()).isEqualTo(id);
        assertThat(workflowEvents()).isEqualTo(3);
        var events = request(admin, get(path + "/history?eventType=WORKFLOW_UPDATED"), 200).get("items");
        assertThat(events.get(0).get("objectId").asString()).isEqualTo(id);
        assertThat(events.get(0).get("objectName").asString()).isEqualTo("Check");
        assertThat(events.get(2).get("objectName").asString()).isEqualTo("Review");
    }

    private long workflowEvents() {
        return jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ? AND event_type = 'WORKFLOW_UPDATED'",
                Long.class, project);
    }

    private JsonNode send(UUID actor, MockHttpServletRequestBuilder request, Object data, int status) throws Exception {
        return request(actor, request.contentType("application/json").content(json.writeValueAsString(data)), status);
    }

    @Test
    void keepsForwardAndBackwardIndependentAndRejectsBrokenPaths() throws Exception {
        var initial = graph();
        var url = path + "/workflow/transitions";
        var first = initial.get("transitions").get(0);
        var data = Map.of("sourceId", column(initial, 2), "targetId", column(initial, 0), "kind", "BACKWARD",
                "allowedRoleIds", List.of(memberRole));
        var back = send(admin, post(url), data, 201);
        var backUrl = url + "/" + back.get("id").asString();
        assertThat(back.get("kind").asString()).isEqualTo("BACKWARD");
        assertThat(back.get("allowedRoleIds").get(0).asString()).isEqualTo(memberRole.toString());
        send(admin, post(url), data, 409);
        send(member, patch(backUrl), Map.of("allowedRoleIds", List.of()), 403);
        var forwardUrl = url + "/" + first.get("id").asString();
        assertThat(request(admin, delete(forwardUrl), 422).get("code").asString()).isEqualTo("INVALID_RETURN");
        assertThat(graph().get("transitions").get(0)).isEqualTo(first);
        assertThat(workflowEvents()).isOne();
        request(admin, delete(backUrl), 204);
        var deleted = request(admin, get(path + "/history?eventType=WORKFLOW_UPDATED"), 200).at("/items/0");
        assertThat(deleted.get("objectId")).isEqualTo(back.get("id"));
        assertThat(deleted.get("objectName").asString()).isEqualTo(initial.at("/columns/2/name").asString()
                + " -> " + initial.at("/columns/0/name").asString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE role_id = ?", Long.class, memberRole))
                .isZero();
        request(admin, delete(forwardUrl), 204);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PROJECT", "COLUMN"})
    void distinguishesInheritedAccessFromAnExplicitEmptyList(String scope) throws Exception {
        var initial = graph();
        var source = column(initial, 0);
        var url = path + "/workflow/transitions";
        grantConfiguration();
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MOVE_TASK', ?, ?, ARRAY[?]::uuid[])",
                memberRole, scope, scope.equals("PROJECT") ? project : UUID.fromString(source), member);
        var before = graph();
        var data = new HashMap<String, Object>();
        data.put("sourceId", source);
        data.put("targetId", column(initial, 2));
        data.put("allowedRoleIds", List.of());
        var error = send(admin, post(url), data, 400);
        assertThat(error.get("code").asString()).isEqualTo("VALIDATION_ERROR");
        assertThat(graph()).isEqualTo(before);
        assertThat(workflowEvents()).isZero();
        batch(400, operation("CREATE_COLUMN", Map.of("name", "Temporary")), operation("CREATE_TRANSITION", data));
        assertThat(graph()).isEqualTo(before);
        assertThat(workflowEvents()).isZero();

        if (scope.equals("PROJECT")) {
            data.remove("allowedRoleIds");
        } else {
            data.put("allowedRoleIds", null);
        }
        var edge = send(member, post(url), data, 201);
        var edgeUrl = url + "/" + edge.get("id").asString();
        assertThat(edge.get("allowedRoleIds").size()).isOne();
        assertThat(edge.get("allowedRoleIds").get(0).asString()).isEqualTo(memberRole.toString());
        send(admin, patch(edgeUrl), java.util.Collections.singletonMap("allowedRoleIds", null), 400);
        send(admin, patch(edgeUrl), Map.of("allowedRoleIds", List.of()), 400);
        var same = send(member, patch(edgeUrl), Map.of("allowedRoleIds", List.of(memberRole)), 200);
        assertThat(same).isEqualTo(edge);
        assertThat(workflowEvents()).isOne();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE role_id = ? AND action = 'MOVE_TASK'",
                Long.class, memberRole)).isOne();
    }

    @Test
    void requiresManagementOnlyWhenCreatingNewGrants() throws Exception {
        var initial = graph();
        var url = path + "/workflow/transitions";
        var source = column(initial, 0);
        var target = column(initial, 2);
        grantConfiguration();
        var grant = Map.of("sourceId", source, "targetId", target, "allowedRoleIds", List.of(memberRole));
        send(member, post(url), grant, 403);
        assertThat(graph()).isEqualTo(initial);
        assertThat(workflowEvents()).isZero();
        var empty = send(member, post(url), Map.of("sourceId", source, "targetId", target,
                "allowedRoleIds", List.of()), 201);
        assertThat(empty.get("allowedRoleIds").isEmpty()).isTrue();
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MOVE_TASK', 'PROJECT', ?, '{}')", memberRole, project);
        var tester = send(admin, post(path + "/roles"), Map.of("name", "Tester"), 201).get("id").asString();
        send(member, post(url), Map.of("sourceId", target, "targetId", source, "kind", "BACKWARD",
                "allowedRoleIds", List.of(memberRole, tester)), 403);
        var back = send(member, post(url), Map.of("sourceId", target, "targetId", source, "kind", "BACKWARD",
                "allowedRoleIds", List.of(memberRole)), 201);
        assertThat(back.get("allowedRoleIds").get(0).asString()).isEqualTo(memberRole.toString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE role_id = ? AND scope_type = 'TRANSITION'",
                Long.class, memberRole)).isZero();
    }

    @Test
    void requiresAllCoveringRolesAndAddsOnlyTheMissingRule() throws Exception {
        var initial = graph();
        var source = column(initial, 0);
        var url = path + "/workflow/transitions";
        var reviewer = send(admin, post(path + "/roles"), Map.of("name", "Reviewer"), 201).get("id").asString();
        var tester = send(admin, post(path + "/roles"), Map.of("name", "Tester"), 201).get("id").asString();
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MOVE_TASK', 'PROJECT', ?, '{}')", memberRole, project);
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MOVE_TASK', 'COLUMN', ?, '{}')",
                UUID.fromString(reviewer), UUID.fromString(source));
        var data = new HashMap<String, Object>();
        data.put("sourceId", source);
        data.put("targetId", column(initial, 2));
        data.put("allowedRoleIds", List.of(memberRole, tester));
        send(admin, post(url), data, 400);
        assertThat(workflowEvents()).isZero();
        data.put("allowedRoleIds", List.of(memberRole, reviewer, tester));
        var edge = send(admin, post(url), data, 201);
        assertThat(edge.get("allowedRoleIds").size()).isEqualTo(3);
        assertThat(jdbc.queryForList("SELECT role_id FROM permission_rules WHERE scope_id = ?",
                UUID.class, UUID.fromString(edge.get("id").asString()))).containsExactly(UUID.fromString(tester));
    }

    @Test
    void rollsBackEarlierReturnChangesWhenTheNextEdgeIsOutsideTheManagedScope() throws Exception {
        var initial = graph();
        var source = column(initial, 2);
        grantConfiguration();
        var result = batch(200, operation("CONFIGURE_RETURN",
                Map.of("sourceId", source, "allowedRoleIds", List.of(memberRole))));
        var first = result.get("transitions").values().stream()
                .filter(edge -> edge.get("targetId").asString().equals(column(initial, 1))
                        && edge.get("kind").asString().equals("BACKWARD")).findFirst().orElseThrow();
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MANAGE_COLUMN_PERMISSIONS', 'TRANSITION', ?, '{}')",
                memberRole, UUID.fromString(first.get("id").asString()));
        var url = path + "/workflow/batch";
        var unchanged = send(member, post(url), Map.of("operations", List.of(
                operation("CONFIGURE_RETURN", Map.of("sourceId", source)))), 200);
        assertThat(unchanged).isEqualTo(result);
        send(member, post(url), Map.of("operations", List.of(
                operation("CREATE_COLUMN", Map.of("name", "Temporary")),
                operation("CONFIGURE_RETURN", Map.of("sourceId", source, "allowedRoleIds", List.of())))), 403);
        assertThat(graph()).isEqualTo(result);
        assertThat(workflowEvents()).isOne();
    }

    private void grantConfiguration() {
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'CONFIGURE_WORKFLOW', 'PROJECT', ?, '{}')", memberRole, project);
    }

    @Test
    void preservesRestrictionsAndRejectsExcludingAnInheritedGrant() throws Exception {
        var initial = graph();
        var edge = initial.get("transitions").get(0);
        var id = UUID.fromString(edge.get("id").asString());
        var url = path + "/workflow/transitions/" + id;
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MOVE_TASK', 'TRANSITION', ?, ARRAY[?]::uuid[])",
                memberRole, id, member);
        send(admin, patch(url), Map.of("allowedRoleIds", List.of(memberRole)), 200);
        assertThat(jdbc.queryForObject("SELECT user_restrictions[1] FROM permission_rules WHERE role_id = ?",
                UUID.class, memberRole)).isEqualTo(member);
        send(admin, patch(url), Map.of("allowedRoleIds", List.of()), 200);
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MOVE_TASK', 'PROJECT', ?, '{}')", memberRole, project);
        send(admin, patch(url), Map.of("allowedRoleIds", List.of()), 400);
        send(admin, patch(url), Map.of("allowedRoleIds", List.of(memberRole)), 200);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE role_id = ?", Long.class, memberRole))
                .isOne();
    }

    private JsonNode graph() throws Exception {
        return request(admin, get(path + "/workflow"), 200);
    }

    private String column(JsonNode graph, int index) {
        return graph.get("columns").get(index).get("id").asString();
    }

    @Test
    void deletesColumnsAndMigratesTasksInOrderOnlyForAdmins() throws Exception {
        var initial = graph();
        var first = column(initial, 0);
        var second = column(initial, 1);
        var url = path + "/workflow/columns/" + first;
        request(admin, delete(url), 422);
        createTask("One");
        createTask("Two");
        send(admin, patch(path + "/workflow/start-column"), Map.of("startColumnId", second), 200);
        createTask("Existing");
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'CONFIGURE_WORKFLOW', 'PROJECT', ?, '{}')", memberRole, project);
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'EDIT_TASK', 'COLUMN', ?, '{}')", memberRole, UUID.fromString(first));
        request(admin, delete(url), 409);
        request(member, delete(url).param("targetColumnId", second), 403);
        request(admin, delete(url).param("targetColumnId", UUID.randomUUID().toString()), 404);
        request(admin, delete(url).param("targetColumnId", second), 204);
        assertThat(jdbc.queryForList("SELECT title FROM tasks WHERE column_id = ? ORDER BY position",
                String.class, UUID.fromString(second))).containsExactly("Existing", "One", "Two");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ? AND event_type = 'TASK_MOVED'",
                Long.class, project)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE scope_id = ?",
                Long.class, UUID.fromString(first))).isZero();
        var after = graph();
        assertThat(after.get("columns").size()).isEqualTo(2);
        assertThat(after.get("transitions").size()).isOne();
        assertThat(workflowEvents()).isEqualTo(2);
    }

    @Test
    void restoresTasksRulesAndHistoryIfRemovingAColumnBreaksAReturn() throws Exception {
        var initial = graph();
        var middle = column(initial, 1);
        send(admin, patch(path + "/workflow/start-column"), Map.of("startColumnId", middle), 200);
        var task = createTask("Keep");
        send(admin, patch(path + "/workflow/start-column"), Map.of("startColumnId", column(initial, 0)), 200);
        send(admin, post(path + "/workflow/transitions"), Map.of("kind", "BACKWARD",
                "sourceId", column(initial, 2), "targetId", column(initial, 0)), 201);
        var edge = initial.get("transitions").get(0).get("id").asString();
        send(admin, patch(path + "/workflow/transitions/" + edge), Map.of("allowedRoleIds", List.of(memberRole)), 200);
        var before = graph();
        request(admin, delete(path + "/workflow/columns/" + middle).param("targetColumnId", column(initial, 2)), 422);
        assertThat(graph()).isEqualTo(before);
        assertThat(request(admin, get(path + "/tasks/" + task.get("id").asString()), 200).get("columnId").asString())
                .isEqualTo(middle);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ? AND event_type = 'TASK_MOVED'",
                Long.class, project)).isZero();
        assertThat(workflowEvents()).isEqualTo(4);
    }

    private JsonNode createTask(String title) throws Exception {
        return send(admin, post(path + "/tasks"), Map.of("title", title), 201);
    }

    @Test
    void configuresReturnsUsingEarlierOperationsAndLocalReferences() throws Exception {
        var before = graph();
        var result = batch(200,
                Map.of("type", "CREATE_COLUMN", "ref", "review", "data", Map.of("name", "Review")),
                operation("UPDATE_COLUMN", Map.of("columnRef", "review", "name", "QA")),
                operation("CREATE_TRANSITION", Map.of("sourceId", column(before, 2), "targetRef", "review")),
                operation("SET_START_COLUMN", Map.of("startColumnRef", "review")),
                operation("CONFIGURE_RETURN", Map.of("sourceRef", "review", "allowedRoleIds", List.of(memberRole))));
        var source = column(result, 3);
        assertThat(result.get("startColumnId").asString()).isEqualTo(source);
        assertThat(result.get("columns").get(3).get("name").asString()).isEqualTo("QA");
        assertThat(result.get("transitions").size()).isEqualTo(6);
        for (int i = 3; i < 6; i++) {
            var edge = result.get("transitions").get(i);
            assertThat(edge.get("sourceId").asString()).isEqualTo(source);
            assertThat(edge.get("kind").asString()).isEqualTo("BACKWARD");
            assertThat(edge.get("allowedRoleIds").get(0).asString()).isEqualTo(memberRole.toString());
        }
        assertThat(graph()).isEqualTo(result);
        assertThat(workflowEvents()).isOne();
        batch(200, operation("CONFIGURE_RETURN", Map.of("sourceId", source, "allowedRoleIds", List.of(memberRole))));
        assertThat(workflowEvents()).isOne();
        assertThat(jdbc.queryForObject("SELECT board_version FROM projects WHERE id = ?", Long.class, project)).isEqualTo(1);
    }

    @Test
    void detectsChangedRestrictionsWhenBatchRestoresTheSameRoleList() throws Exception {
        var edge = UUID.fromString(graph().at("/transitions/0/id").asString());
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MOVE_TASK', 'TRANSITION', ?, ARRAY[?]::uuid[])",
                memberRole, edge, member);
        var before = graph();
        var remove = operation("UPDATE_TRANSITION", Map.of("transitionId", edge, "allowedRoleIds", List.of()));
        var restore = operation("UPDATE_TRANSITION", Map.of("transitionId", edge, "allowedRoleIds", List.of(memberRole)));
        assertThat(batch(200, remove, restore)).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT cardinality(user_restrictions) FROM permission_rules WHERE role_id = ?",
                Integer.class, memberRole)).isZero();
        assertThat(workflowEvents()).isOne();
        batch(200, remove, restore);
        assertThat(workflowEvents()).isOne();
        assertThat(jdbc.queryForObject("SELECT board_version FROM projects WHERE id = ?", Long.class, project)).isOne();
    }

    @Test
    void acceptsReplacementPathsAndRollsBackOnTheLastOperation() throws Exception {
        var initial = graph();
        var first = column(initial, 0);
        var last = column(initial, 2);
        var back = send(admin, post(path + "/workflow/transitions"),
                Map.of("sourceId", last, "targetId", first, "kind", "BACKWARD"), 201);
        var drop = operation("DELETE_TRANSITION", Map.of("transitionId",
                initial.get("transitions").get(0).get("id").asString()));
        var replace = operation("CREATE_TRANSITION", Map.of("sourceId", first, "targetId", last));
        var after = batch(200, drop, replace);
        assertThat(after.get("transitions").size()).isEqualTo(3);
        batch(409, operation("UPDATE_TRANSITION", Map.of("transitionId", back.get("id").asString(),
                        "allowedRoleIds", List.of(memberRole))),
                operation("DELETE_COLUMN", Map.of("columnId", column(initial, 1))), replace);
        assertThat(graph()).isEqualTo(after);
        assertThat(workflowEvents()).isEqualTo(2);
    }

    @Test
    void rejectsInvalidRefsAndSingleTargetFieldsInMassReturns() throws Exception {
        var before = graph();
        var create = Map.of("type", "CREATE_COLUMN", "ref", "new", "data", Map.of("name", "New"));
        batch(400, create, create);
        batch(400, operation("SET_START_COLUMN", Map.of("startColumnRef", "new")), create);
        batch(422, create, operation("CONFIGURE_RETURN", Map.of("sourceRef", "new")));
        for (var field : List.of("mode", "targetId", "targetRef")) {
            var invalid = batch(400, operation("CONFIGURE_RETURN", Map.of("sourceId", column(before, 2), field, "x")));
            assertThat(invalid.get("code").asString()).isEqualTo("VALIDATION_ERROR");
        }
        assertThat(graph()).isEqualTo(before);
        assertThat(workflowEvents()).isZero();
    }

    private Map<String, Object> operation(String type, Map<String, ?> data) {
        return Map.of("type", type, "data", data);
    }

    private JsonNode batch(int status, Object... operations) throws Exception {
        return send(admin, post(path + "/workflow/batch"), Map.of("operations", operations), status);
    }

    @Test
    void serializesDuplicateEdgesAndConcurrentReorders() throws Exception {
        var initial = graph();
        var url = path + "/workflow/transitions";
        var edge = json.writeValueAsString(Map.of("sourceId", column(initial, 0), "targetId", column(initial, 2)));
        Callable<Integer> create = () -> perform(admin, post(url).contentType("application/json").content(edge)).getStatus();
        assertThat(race(create, create)).containsExactlyInAnyOrder(201, 409);
        var columns = path + "/workflow/columns/";
        assertThat(race(() -> reorder(columns + column(initial, 0), 2),
                () -> reorder(columns + column(initial, 2), 0))).containsExactly(200, 200);
        var after = graph();
        assertThat(after.get("columns").size()).isEqualTo(3);
        assertThat(after.get("transitions").size()).isEqualTo(3);
        for (int i = 0; i < 3; i++) {
            assertThat(after.get("columns").get(i).get("position").asInt()).isEqualTo(i);
        }
    }

    @Test
    void serializesMoveAndTargetDeletion() throws Exception {
        var initial = graph();
        var task = createTask("Concurrent");
        var target = column(initial, 1);
        var statuses = race(() -> move(task, initial),
                () -> perform(admin, delete(path + "/workflow/columns/" + target)).getStatus());
        assertThat(statuses).isIn(List.of(200, 409), List.of(404, 204));
        assertThat(graph().get("columns").size()).isEqualTo(statuses.get(0) == 200 ? 3 : 2);
    }

    @Test
    void serializesMoveAndTransitionRemoval() throws Exception {
        var initial = graph();
        var task = createTask("Concurrent");
        var edge = initial.get("transitions").get(0).get("id").asString();
        var statuses = race(() -> move(task, initial),
                () -> perform(admin, delete(path + "/workflow/transitions/" + edge)).getStatus());
        assertThat(statuses).isIn(List.of(200, 204), List.of(422, 204));
        var saved = request(admin, get(path + "/tasks/" + task.get("id").asString()), 200);
        assertThat(saved.get("columnId").asString()).isEqualTo(column(initial, statuses.get(0) == 200 ? 1 : 0));
    }

    @Test
    void neverLeavesOrphanedRulesWhenGrantRacesWithDeletion() throws Exception {
        var edge = graph().get("transitions").get(0).get("id").asString();
        var url = path + "/workflow/transitions/" + edge;
        var grant = json.writeValueAsString(Map.of("allowedRoleIds", List.of(memberRole)));
        var statuses = race(() -> perform(admin, patch(url).contentType("application/json").content(grant)).getStatus(),
                () -> perform(admin, delete(url)).getStatus());
        assertThat(statuses).isIn(List.of(200, 204), List.of(404, 204));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE scope_id = ?",
                Long.class, UUID.fromString(edge))).isZero();
    }

    @Test
    void checksProjectBoundariesAndScopedDelegation() throws Exception {
        var other = "/api/projects/" + createProject(admin).get("id").asString() + "/workflow";
        var foreign = request(admin, get(other), 200);
        var initial = graph();
        var url = path + "/workflow/transitions";
        send(admin, post(url), Map.of("sourceId", column(initial, 0), "targetId", column(foreign, 1)), 404);
        send(admin, patch(url + "/" + foreign.get("transitions").get(0).get("id").asString()), Map.of("kind", "FORWARD"), 404);
        var edge = initial.get("transitions").get(0).get("id").asString();
        var otherEdge = initial.get("transitions").get(1).get("id").asString();
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'MANAGE_COLUMN_PERMISSIONS', 'COLUMN', ?, '{}')",
                memberRole, UUID.fromString(column(initial, 0)));
        send(member, patch(url + "/" + edge), Map.of("allowedRoleIds", List.of(memberRole)), 403);
        send(admin, patch(url + "/" + otherEdge), Map.of("allowedRoleIds", List.of(memberRole)), 200);
        send(member, patch(url + "/" + otherEdge), Map.of("allowedRoleIds", List.of()), 403);
        send(admin, patch(url + "/" + otherEdge), Map.of("allowedRoleIds", List.of()), 200);
        send(member, patch(url + "/" + edge), Map.of("kind", "BACKWARD"), 403);
        send(admin, patch(url + "/" + edge), Map.of("allowedRoleIds", List.of(memberRole)), 200);
        send(member, patch(url + "/" + edge), Map.of("allowedRoleIds", List.of()), 200);
        assertThat(graph()).isEqualTo(initial);
    }

    private int move(JsonNode task, JsonNode initial) throws Exception {
        var data = Map.of("expectedColumnId", column(initial, 0), "targetColumnId", column(initial, 1));
        return perform(admin, post(path + "/tasks/" + task.get("id").asString() + "/move")
                .contentType("application/json").content(json.writeValueAsString(data))).getStatus();
    }

    private int reorder(String url, int position) throws Exception {
        return perform(admin, patch(url).contentType("application/json")
                .content(json.writeValueAsString(Map.of("position", position)))).getStatus();
    }

    private List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return first.call();
            });
            var b = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return second.call();
            });
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        }
    }

    @Test
    void clearsOnlyCreationRulesOfThePreviousStartOnFinalChange() throws Exception {
        var initial = graph();
        var old = column(initial, 0);
        var next = column(initial, 1);
        for (var action : List.of("CREATE_TASK", "EDIT_TASK")) {
            jdbc.update("INSERT INTO permission_rules VALUES (?, ?, 'COLUMN', ?, '{}')",
                    memberRole, action, UUID.fromString(old));
        }
        var change = operation("SET_START_COLUMN", Map.of("startColumnId", next));
        batch(200, change, operation("SET_START_COLUMN", Map.of("startColumnId", old)));
        send(member, post(path + "/tasks"), Map.of("title", "Allowed"), 201);
        batch(200, change);
        send(member, post(path + "/tasks"), Map.of("title", "Denied"), 403);
        assertThat(jdbc.queryForList("SELECT action FROM permission_rules WHERE role_id = ?", String.class, memberRole))
                .containsExactly("EDIT_TASK");
    }

    private UUID user() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name, email, password_hash) VALUES (?, 'User', ?, 'hash')",
                id, id + "@example.com");
        return id;
    }

    private JsonNode createProject(UUID owner) throws Exception {
        return request(owner, post("/api/projects").contentType("application/json")
                .content(json.writeValueAsString(Map.of("name", "Project"))), 201);
    }

    private JsonNode request(UUID actor, MockHttpServletRequestBuilder request, int status) throws Exception {
        var response = perform(actor, request);
        var body = response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        return body.isEmpty() ? null : json.readTree(body);
    }

    private MockHttpServletResponse perform(UUID actor, MockHttpServletRequestBuilder request) throws Exception {
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        return mvc.perform(request.with(authentication(auth)).with(csrf().asHeader())).andReturn().getResponse();
    }
}
