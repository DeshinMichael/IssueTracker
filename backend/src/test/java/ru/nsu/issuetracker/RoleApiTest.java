package ru.nsu.issuetracker;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import ru.nsu.issuetracker.history.model.ActivityEvent;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.recording.repository.HistoryRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
class RoleApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @MockitoSpyBean HistoryRepository events;
    MockMvc mvc;
    UUID admin;
    UUID member;
    UUID project;
    UUID adminRole;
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
        adminRole = UUID.fromString(created.get("currentUserRole").get("id").asString());
        memberRole = jdbc.queryForObject("SELECT id FROM roles WHERE project_id = ? AND name = 'Участник'",
                UUID.class, project);
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, member, memberRole);
    }

    @Test
    void listsOnlyProjectRolesAndMembersForParticipants() throws Exception {
        var outsider = user();
        createProject(outsider);
        var roles = request(member, get(path + "/roles"), 200).get("items");
        assertThat(roles.size()).isEqualTo(2);
        for (var role : roles) {
            assertThat(role.get("isSystem").asBoolean()).isTrue();
            assertThat(role.get("hasAllPermissions").asBoolean())
                    .isEqualTo(role.get("id").asString().equals(adminRole.toString()));
            assertThat(role.get("permissions").get("tasks").get("rules").size()).isZero();
        }
        var members = request(member, get(path + "/members"), 200).get("items");
        assertThat(members.size()).isEqualTo(2);
        for (var item : members) {
            var id = item.get("user").get("id").asString();
            assertThat(id).isIn(admin.toString(), member.toString());
            assertThat(item.get("user").get("email").asString()).isEqualTo(id + "@example.com");
            assertThat(item.get("joinedAt").asString()).isNotBlank();
        }
        for (var route : List.of("/roles", "/members")) {
            assertThat(request(outsider, get(path + route), 404).get("code").asString()).isEqualTo("PROJECT_NOT_FOUND");
        }
    }

    @Test
    void transfersAdministrationAndProtectsLastAdmin() throws Exception {
        assertThat(assign(member, member, adminRole, 403).get("code").asString()).isEqualTo("FORBIDDEN");
        assertThat(assign(admin, admin, memberRole, 409).get("code").asString()).isEqualTo("LAST_PROJECT_ADMIN");
        assertThat(assign(admin, member, adminRole, 200).get("role").get("hasAllPermissions").asBoolean()).isTrue();
        assign(member, admin, memberRole, 200);
        assign(admin, admin, adminRole, 403);
        assertThat(jdbc.queryForObject("SELECT board_version FROM projects WHERE id = ?", Long.class, project)).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM activity_events WHERE project_id = ? AND event_type = 'MEMBER_ROLE_CHANGED'
                """, Long.class, project)).isEqualTo(2);
    }

    @Test
    void createsOrdinaryRoleAndAssignsItAtomically() throws Exception {
        var role = createRole(Map.of("name", " Тестировщик ", "description", " QA ", "userIds", List.of(member),
                "permissions", Map.of("workflow", Map.of("rules", List.of()))), 201);
        assertThat(role.get("name").asString()).isEqualTo("Тестировщик");
        assertThat(role.get("description").asString()).isEqualTo("QA");
        assertThat(role.get("isSystem").asBoolean()).isFalse();
        assertThat(role.get("hasAllPermissions").asBoolean()).isFalse();
        assertThat(roleOf(member).toString()).isEqualTo(role.get("id").asString());
        assertThat(jdbc.queryForObject("SELECT board_version FROM projects WHERE id = ?", Long.class, project)).isEqualTo(1);
        assertThat(createRole(Map.of("name", "тестировщик"), 409).get("code").asString())
                .isEqualTo("ROLE_NAME_ALREADY_EXISTS");
        createRole(Map.of("name", "Admin", "hasAllPermissions", true), 400);
        createRole(Map.of("name", "Role", "permissions", Map.of("tasks",
                Map.of("rules", List.of(Map.of("action", "EDIT_TASK"))))), 400);
    }

    @Test
    void rejectsForeignTargetsAndUnauthorizedWritesWithoutEvents() throws Exception {
        var outsider = user();
        var foreignRole = UUID.fromString(createProject(outsider).get("currentUserRole").get("id").asString());
        assertThat(assign(admin, member, foreignRole, 404).get("code").asString()).isEqualTo("ROLE_NOT_FOUND");
        assertThat(assign(admin, outsider, memberRole, 404).get("code").asString()).isEqualTo("MEMBER_NOT_FOUND");
        assertThat(assign(outsider, member, adminRole, 404).get("code").asString()).isEqualTo("PROJECT_NOT_FOUND");
        request(member, post(path + "/roles").contentType("application/json").content("{\"name\":\"QA\"}"), 403);
        request(admin, patch(path + "/members/" + member).contentType("application/json").content("{}"), 400);
        createRole(Map.of("name", "QA", "userIds", List.of(member, outsider)), 404);
        assertUnchanged();
    }

    @Test
    void validatesUnicodeLengthsAndScopesNamesToProject() throws Exception {
        var name = "😀".repeat(60);
        var text = "😀".repeat(500);
        createRole(Map.of("name", " "), 400);
        createRole(Map.of("name", name + "a"), 400);
        createRole(Map.of("name", name, "description", text + "a"), 400);
        createRole(Map.of("name", "Other", "isSystem", true), 400);
        createRole(Map.of("name", name, "description", text), 201);
        var other = createProject(admin).get("id").asString();
        request(admin, post("/api/projects/" + other + "/roles").contentType("application/json")
                .content(json.writeValueAsString(Map.of("name", name))), 201);
        assertThat(jdbc.queryForObject("""
                SELECT object_name FROM activity_events WHERE project_id = ? AND event_type = 'ROLE_CREATED'
                """, String.class, project)).isEqualTo(name);
    }

    @Test
    void rejectsRemovingAllAdminsInOneAssignment() throws Exception {
        assign(admin, member, adminRole, 200);
        var error = createRole(Map.of("name", "QA", "userIds", List.of(member, admin)), 409);
        assertThat(error.get("code").asString()).isEqualTo("LAST_PROJECT_ADMIN");
        assertThat(roleOf(admin)).isEqualTo(adminRole);
        assertThat(roleOf(member)).isEqualTo(adminRole);
        assertThat(request(admin, get(path + "/roles"), 200).get("items").size()).isEqualTo(2);
        assertThat(eventCount()).isEqualTo(2);
    }

    @Test
    void rollsBackAssignmentsAndCreationWhenHistoryFailsAfterInsert() throws Exception {
        doAnswer(call -> {
            call.callRealMethod();
            ActivityEvent event = call.getArgument(0);
            if (event.eventType() == EventType.MEMBER_ROLE_CHANGED) {
                throw new IllegalStateException("History unavailable");
            }
            return null;
        }).when(events).append(any());
        assign(admin, member, adminRole, 500);
        assertUnchanged();
        createRole(Map.of("name", "QA", "userIds", List.of(member)), 500);
        assertUnchanged();
    }

    @Test
    void concurrentDemotionsLeaveOneAdministrator() throws Exception {
        assign(admin, member, adminRole, 200);
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> demoteSelf(start, admin));
            var second = pool.submit(() -> demoteSelf(start, member));
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(List.of(roleOf(admin), roleOf(member))).containsExactlyInAnyOrder(adminRole, memberRole);
        assertThat(eventCount()).isEqualTo(3);
    }

    @Test
    void appliesColumnAndTransitionRulesToTheBoardAndTaskWrites() throws Exception {
        var other = user();
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, other, memberRole);
        var edge = firstEdge();
        var source = edge.get("sourceId").asString();
        var target = edge.get("targetId").asString();
        var edgeId = edge.get("id").asString();
        var create = rule("CREATE_TASK", "COLUMN", source);
        var move = Map.of("action", "MOVE_TASK", "scopeType", "TRANSITION", "scopeId", edgeId,
                "userRestrictions", List.of(member));
        var permissions = Map.of("tasks", group(create), "workflow", group(move),
                "commentsAndHistory", group(rule("COMMENT_TASK", "PROJECT", project)),
                "projectAccess", group(rule("VIEW_MEMBER_ACTIVITY", "PROJECT", project)),
                "projectAndMembers", group(rule("INVITE_MEMBER", "PROJECT", project)));
        var role = createRole(Map.of("name", "Worker", "permissions", permissions,
                "userIds", List.of(member, other)), 201);
        var roleId = UUID.fromString(role.get("id").asString());
        assertThat(firstEdge().get("allowedRoleIds").get(0).asString()).isEqualTo(roleId.toString());
        var task = request(member, post(path + "/tasks").contentType("application/json")
                .content("{\"title\":\"Test\"}"), 201);
        var url = path + "/tasks/" + task.get("id").asString();
        var body = json.writeValueAsString(Map.of("expectedColumnId", source, "targetColumnId", target));
        var count = eventCount();
        request(other, post(url + "/move").contentType("application/json").content(body), 403);
        assertThat(request(other, get(url), 200).get("columnId").asString()).isEqualTo(source);
        assertThat(eventCount()).isEqualTo(count);
        request(member, post(url + "/move").contentType("application/json").content(body), 200);

        var updated = changeRules(admin, roleId, Map.of("workflow", group()), 200);
        assertThat(updated.get("name").asString()).isEqualTo("Worker");
        for (var key : List.of("tasks", "commentsAndHistory", "projectAccess", "projectAndMembers")) {
            assertThat(updated.get("permissions").get(key)).isEqualTo(role.get("permissions").get(key));
        }
        assertThat(firstEdge().get("allowedRoleIds").isEmpty()).isTrue();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM activity_events WHERE object_id = ? AND event_type = 'ROLE_UPDATED'
                """, Long.class, roleId)).isOne();
    }

    @Test
    void rejectsInvalidRulesAndForeignReferencesWithoutWritingHistory() throws Exception {
        var create = rule("CREATE_TASK", "PROJECT", project);
        changeRules(admin, memberRole, Map.of("tasks", group(create, create)), 400);
        changeRules(admin, memberRole, Map.of("workflow", group(create)), 400);
        changeRules(admin, memberRole, Map.of("tasks", group(rule("UNKNOWN", "PROJECT", project))), 400);
        changeRules(admin, memberRole, Map.of("tasks", group(rule("CREATE_TASK", "TASK", project))), 400);
        changeRules(admin, memberRole, Map.of("tasks", group(Map.of("action", "EDIT_TASK",
                "scopeType", "PROJECT", "scopeId", project, "userRestrictions", List.of(member, member)))), 400);
        changeRules(admin, memberRole, Map.of("tasks", group(Map.of("action", "EDIT_TASK",
                "scopeType", "PROJECT", "scopeId", project, "userRestrictions", List.of(user())))), 404);
        var foreign = createProject(admin).get("id").asString();
        var foreignTask = request(admin, post("/api/projects/" + foreign + "/tasks")
                .contentType("application/json").content("{\"title\":\"Other\"}"), 201);
        var invalid = rule("EDIT_TASK", "TASK", foreignTask.get("id").asString());
        var error = changeRules(admin, memberRole, Map.of("tasks", group(create, invalid)), 404);
        assertThat(error.get("code").asString()).isEqualTo("TASK_NOT_FOUND");
        changeRules(admin, adminRole, Map.of("tasks", group(create)), 403);
        assertUnchanged();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM permission_rules WHERE role_id = ?",
                Long.class, memberRole)).isZero();
    }

    @Test
    void restoresThePreviousRulesWhenRecordingAnUpdateFails() throws Exception {
        changeRules(admin, memberRole, Map.of("tasks", group(rule("CREATE_TASK", "PROJECT", project))), 200);
        var before = request(member, get(path + "/roles"), 200);
        var count = eventCount();
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("History unavailable");
        }).when(events).append(any());
        changeRules(admin, memberRole, Map.of("tasks", group()), 500);
        assertThat(request(member, get(path + "/roles"), 200)).isEqualTo(before);
        assertThat(eventCount()).isEqualTo(count);
    }

    @Test
    void rejectsRulesForWorkflowResourcesFromAnotherProject() throws Exception {
        var other = createProject(admin).get("id").asString();
        var board = request(admin, get("/api/projects/" + other + "/board"), 200);
        var edge = board.get("workflow").get("transitions").get(0);
        var move = rule("MOVE_TASK", "TRANSITION", edge.get("id").asString());
        var create = rule("CREATE_TASK", "COLUMN", edge.get("sourceId").asString());
        assertThat(changeRules(admin, memberRole, Map.of("workflow", group(move)), 404).get("code").asString())
                .isEqualTo("TRANSITION_NOT_FOUND");
        assertThat(changeRules(admin, memberRole, Map.of("tasks", group(create)), 404).get("code").asString())
                .isEqualTo("COLUMN_NOT_FOUND");
        assertUnchanged();
    }

    @Test
    void preventsPrivilegeEscalationViaRulesAndAssignments() throws Exception {
        var manage = group(rule("MANAGE_PROJECT_PERMISSIONS", "PROJECT", project),
                rule("MANAGE_TASK_PERMISSIONS", "PROJECT", project));
        var limited = group(Map.of("action", "CREATE_TASK", "scopeType", "PROJECT",
                "scopeId", project, "userRestrictions", List.of(member)));
        changeRules(admin, memberRole, Map.of("projectAndMembers", manage, "tasks", limited), 200);
        var unlimited = Map.of("tasks", group(rule("CREATE_TASK", "PROJECT", project)));
        var stronger = createRole(Map.of("name", "Lead", "permissions", unlimited), 201);
        var strongerId = UUID.fromString(stronger.get("id").asString());
        var count = eventCount();
        changeRules(member, memberRole, unlimited, 403);
        changeRules(member, memberRole, Map.of("tasks", group(rule("DELETE_TASK", "PROJECT", project))), 403);
        assign(member, member, adminRole, 403);
        assign(member, admin, memberRole, 403);
        assign(member, member, strongerId, 403);
        assertThat(eventCount()).isEqualTo(count);
        assertThat(roleOf(member)).isEqualTo(memberRole);
        assertThat(roleOf(admin)).isEqualTo(adminRole);
    }

    @Test
    void blocksConvertingColumnAccessIntoTaskAccessViaRoleChangesAndAssignments() throws Exception {
        var task = request(admin, post(path + "/tasks").contentType("application/json")
                .content("{\"title\":\"Test\"}"), 201);
        var columnRule = rule("EDIT_TASK", "COLUMN", task.get("columnId").asString());
        var taskRule = rule("EDIT_TASK", "TASK", task.get("id").asString());
        var manage = group(rule("MANAGE_TASK_PERMISSIONS", "PROJECT", project),
                rule("MANAGE_PROJECT_PERMISSIONS", "PROJECT", project));
        changeRules(admin, memberRole, Map.of("projectAndMembers", manage, "tasks", group(columnRule)), 200);
        var role = createRole(Map.of("name", "Editor", "permissions", Map.of("tasks", group(taskRule))), 201);
        var before = request(member, get(path + "/roles"), 200);
        var count = eventCount();
        changeRules(member, memberRole, Map.of("tasks", group(columnRule, taskRule)), 403);
        assign(member, member, UUID.fromString(role.get("id").asString()), 403);
        assertThat(roleOf(member)).isEqualTo(memberRole);
        assertThat(request(member, get(path + "/roles"), 200)).isEqualTo(before);
        assertThat(eventCount()).isEqualTo(count);
    }

    @Test
    void limitsWorkflowDelegationToOutgoingTransitionsAndPreservesOtherRules() throws Exception {
        var edges = request(admin, get(path + "/board"), 200).get("workflow").get("transitions");
        var first = edges.get(0);
        var column = first.get("sourceId").asString();
        var local = rule("MOVE_TASK", "TRANSITION", first.get("id").asString());
        var outside = rule("MOVE_TASK", "TRANSITION", edges.get(1).get("id").asString());
        changeRules(admin, memberRole, Map.of("projectAndMembers",
                group(rule("MANAGE_COLUMN_PERMISSIONS", "COLUMN", column)),
                "workflow", group(rule("MOVE_TASK", "COLUMN", column))), 200);
        var role = createRole(Map.of("name", "Mover", "permissions", Map.of("workflow", group(outside))), 201);
        var id = UUID.fromString(role.get("id").asString());
        changeRules(member, id, Map.of("workflow", group(local)), 403);
        changeRules(member, id, Map.of("workflow", group(local, outside)), 200);
        assertThat(firstEdge().get("allowedRoleIds").size()).isEqualTo(2);
    }

    private JsonNode firstEdge() throws Exception {
        return request(member, get(path + "/board"), 200).get("workflow").get("transitions").get(0);
    }

    @Test
    void checksTaskAndColumnPermissionsForTagsAndMixedPatches() throws Exception {
        var task = request(admin, post(path + "/tasks").contentType("application/json").content("""
                {"title":"Original"}
                """), 201);
        var url = path + "/tasks/" + task.get("id").asString();
        var edit = rule("EDIT_TASK", "COLUMN", task.get("columnId").asString());
        var tag = rule("ADD_TAG", "TASK", task.get("id").asString());
        var mixed = """
                {"title":"Changed","tags":["api"]}
                """;
        changeRules(admin, memberRole, Map.of("tasks", group(edit, rule("CREATE_TASK", "PROJECT", project))), 200);
        request(member, post(path + "/tasks").contentType("application/json").content(mixed), 403);
        request(member, patch(url).contentType("application/json").content(mixed), 403);
        assertThat(request(member, get(path + "/tags"), 200).get("items").isEmpty()).isTrue();
        assertThat(request(member, get(url), 200)).isEqualTo(task);
        changeRules(admin, memberRole, Map.of("tasks", group(tag)), 200);
        request(member, patch(url).contentType("application/json").content(mixed), 403);
        request(member, patch(url).contentType("application/json").content("""
                {"tags":["one","two"]}
                """), 200);
        request(member, patch(url).contentType("application/json").content("""
                {"tags":["two","one"]}
                """), 200);
        request(member, patch(url).contentType("application/json").content("""
                {"tags":null}
                """), 200);
        assertThat(request(member, get(url), 200).get("tags").isEmpty()).isTrue();
        assertThat(request(member, get(path + "/tags"), 200).get("items").size()).isEqualTo(2);
        changeRules(admin, memberRole, Map.of("tasks", group(tag, edit)), 200);
        var saved = request(member, patch(url).contentType("application/json").content(mixed), 200);
        assertThat(saved.get("title").asString()).isEqualTo("Changed");
        assertThat(saved.get("tags").get(0).asString()).isEqualTo("api");
    }

    @Test
    void removesMemberFromTasksAndRestrictionsOnlyInThisProject() throws Exception {
        var other = createProject(member).get("id").asString();
        var task = request(admin, post(path + "/tasks").contentType("application/json")
                .content(json.writeValueAsString(Map.of("title", "Fix", "assigneeIds", List.of(member, admin)))), 201);
        var id = UUID.fromString(task.get("id").asString());
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'EDIT_TASK', 'TASK', ?, ARRAY[?])", memberRole, id, member);
        jdbc.update("INSERT INTO permission_rules VALUES (?, 'ADD_TAG', 'TASK', ?, ARRAY[?, ?])", memberRole, id, member, admin);
        request(admin, delete(path + "/members/" + member), 204);
        assertThat(request(member, get(path + "/board"), 404).get("code").asString()).isEqualTo("PROJECT_NOT_FOUND");
        request(member, get("/api/projects/" + other + "/board"), 200);
        var updated = request(admin, get(path + "/tasks/" + id), 200);
        assertThat(updated.get("assignees").size()).isOne();
        assertThat(updated.get("assignees").get(0).get("id").asString()).isEqualTo(admin.toString());
        assertThat(updated.get("updatedAt")).isNotEqualTo(task.get("updatedAt"));
        assertThat(jdbc.queryForList("SELECT action FROM permission_rules WHERE role_id = ?", String.class, memberRole))
                .containsExactly("ADD_TAG");
        assertThat(jdbc.queryForObject("SELECT user_restrictions = ARRAY[?] FROM permission_rules WHERE role_id = ?",
                Boolean.class, admin, memberRole)).isTrue();
        assertThat(jdbc.queryForObject("""
                SELECT changes->0->'beforeValue'->0->>'id' FROM activity_events
                WHERE task_id = ? AND event_type = 'TASK_UPDATED'
                """, String.class, id)).isEqualTo(member.toString());
        assertThat(jdbc.queryForObject("""
                SELECT object_name FROM activity_events WHERE project_id = ? AND object_id = ? AND event_type = 'MEMBER_REMOVED'
                """, String.class, project, member)).isEqualTo("User");
        request(admin, delete(path + "/members/" + member), 404);
    }

    @Test
    void delegatedRemovalDoesNotAllowRemovingAnAdministrator() throws Exception {
        var secondAdmin = user();
        var otherMember = user();
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, secondAdmin, adminRole);
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, otherMember, memberRole);
        changeRules(admin, memberRole, Map.of("projectAndMembers",
                group(rule("REMOVE_MEMBER", "PROJECT", project))), 200);
        var count = eventCount();
        var removeAdmin = path + "/members/" + secondAdmin;
        assertThat(request(member, delete(removeAdmin), 403).get("code").asString()).isEqualTo("FORBIDDEN");
        assertThat(roleOf(secondAdmin)).isEqualTo(adminRole);
        assertThat(eventCount()).isEqualTo(count);
        assertThat(jdbc.queryForObject("SELECT board_version FROM projects WHERE id = ?", Long.class, project)).isOne();

        request(member, delete(path + "/members/" + otherMember), 204);
        request(admin, delete(removeAdmin), 204);
        request(member, delete(path + "/members/" + admin), 403);
    }

    @Test
    void allowsLeavingWithoutRemovalRightsButProtectsLastAdmin() throws Exception {
        var removeAdmin = path + "/members/" + admin;
        request(member, delete(removeAdmin), 403);
        assertThat(request(admin, delete(removeAdmin), 409).get("code").asString()).isEqualTo("LAST_PROJECT_ADMIN");
        request(member, delete(path + "/members/" + member), 204);
        request(admin, delete(removeAdmin), 409);
        assertThat(roleOf(admin)).isEqualTo(adminRole);
    }

    @Test
    void onlyAdministratorsCanEditProjectSettings() throws Exception {
        var body = "{\"name\":\"Updated\"}";
        changeRules(admin, memberRole, Map.of("projectAndMembers",
                group(rule("MANAGE_PROJECT_PERMISSIONS", "PROJECT", project))), 200);
        var count = eventCount();
        request(member, patch(path).contentType("application/json").content(body), 403);
        request(user(), patch(path).contentType("application/json").content(body), 404);
        assertThat(eventCount()).isEqualTo(count);
        assertThat(request(admin, get(path + "/board"), 200).at("/project/name").asString()).isEqualTo("Project");
        assign(admin, member, adminRole, 200);
        var updated = request(member, patch(path).contentType("application/json").content(body), 200);
        assertThat(updated.get("name").asString()).isEqualTo("Updated");
    }

    @Test
    void requiresAdminAndExactProjectNameBeforeDeletion() throws Exception {
        var correct = "{\"confirmationName\":\"Project\"}";
        request(member, delete(path).contentType("application/json").content(correct), 403);
        request(user(), delete(path).contentType("application/json").content(correct), 404);
        for (var body : List.of("{}", "{\"confirmationName\":null}", "{\"confirmationName\":\"\"}")) {
            var error = request(admin, delete(path).contentType("application/json").content(body), 400);
            assertThat(error.get("code").asString()).isEqualTo("VALIDATION_ERROR");
            assertThat(error.get("fieldErrors").get(0).get("code").asString()).isEqualTo("REQUIRED");
        }
        for (var name : List.of("project", " Project", "Project ")) {
            var body = json.writeValueAsString(Map.of("confirmationName", name));
            var error = request(admin, delete(path).contentType("application/json").content(body), 400);
            assertThat(error.get("code").asString()).isEqualTo("INVALID_CONFIRMATION");
        }
        assertUnchanged();
    }

    @Test
    void delegatedAdminDeletesOnlyTheConfirmedProjectAndItsHistory() throws Exception {
        var other = createProject(admin).get("id").asString();
        var otherPath = "/api/projects/" + other;
        var otherTask = request(admin, post(otherPath + "/tasks").contentType("application/json")
                .content("{\"title\":\"Keep\"}"), 201);
        var task = request(admin, post(path + "/tasks").contentType("application/json")
                .content(json.writeValueAsString(Map.of("title", "Fix", "assigneeIds", List.of(member), "tags", List.of("bug")))), 201);
        var id = UUID.fromString(task.get("id").asString());
        request(admin, post(path + "/tasks/" + id + "/comments").contentType("application/json")
                .content("{\"text\":\"Note\"}"), 201);
        jdbc.update("""
                INSERT INTO project_invitations (id, project_id, invitee_id, initiator_id, email, role_id, role_name,
                    token_hash, status, delivery_status, created_at, expires_at)
                VALUES (?, ?, ?, ?, 'invite@example.com', ?, 'Member', ?, 'PENDING', 'SENT', now(), now() + interval '7 days')
                """, UUID.randomUUID(), project, user(), admin, memberRole, UUID.randomUUID().toString());
        assign(admin, member, adminRole, 200);
        request(member, delete(path).contentType("application/json").content("{\"confirmationName\":\"Project\"}"), 204);
        request(admin, get(path + "/board"), 404);
        for (var table : List.of("tasks", "workflows", "roles", "project_members", "project_invitations",
                "project_tags", "activity_events")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE project_id = ?", Long.class, project))
                    .as(table).isZero();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM task_comments WHERE task_id = ?", Long.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id IN (?, ?)", Long.class, admin, member)).isEqualTo(2);
        request(admin, get(otherPath + "/tasks/" + otherTask.get("id").asString()), 200);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ?", Long.class,
                UUID.fromString(other))).isEqualTo(2);
    }

    @Test
    void concurrentAdminExitsLeaveOneAdministrator() throws Exception {
        assign(admin, member, adminRole, 200);
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> leave(start, admin));
            var second = pool.submit(() -> leave(start, member));
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(204, 409);
        }
        assertThat(jdbc.queryForList("SELECT role_id FROM project_members WHERE project_id = ?", UUID.class, project))
                .containsExactly(adminRole);
        assertThat(eventCount()).isEqualTo(3);
    }

    private int leave(CyclicBarrier start, UUID actor) throws Exception {
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        var request = delete(path + "/members/" + actor).with(authentication(auth)).with(csrf().asHeader());
        start.await(10, TimeUnit.SECONDS);
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    @Test
    void historyFailureRestoresDeletedTaskAndRemovedMemberWithAssignments() throws Exception {
        var task = request(admin, post(path + "/tasks").contentType("application/json")
                .content(json.writeValueAsString(Map.of("title", "Fix", "assigneeIds", List.of(member)))), 201);
        var url = path + "/tasks/" + task.get("id").asString();
        request(admin, post(url + "/comments").contentType("application/json").content("{\"text\":\"Keep\"}"), 201);
        var count = eventCount();
        doAnswer(call -> {
            call.callRealMethod();
            ActivityEvent event = call.getArgument(0);
            if (event.eventType() == EventType.TASK_DELETED || event.eventType() == EventType.MEMBER_REMOVED) {
                throw new IllegalStateException("History unavailable");
            }
            return null;
        }).when(events).append(any());
        request(admin, delete(url), 500);
        request(admin, delete(path + "/members/" + member), 500);
        assertThat(request(member, get(url), 200)).isEqualTo(task);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM task_comments WHERE task_id = ?", Long.class,
                UUID.fromString(task.get("id").asString()))).isOne();
        assertThat(eventCount()).isEqualTo(count);
    }

    @Test
    void memberActivityAndProjectHistoryHaveIndependentPermissions() throws Exception {
        var activity = path + "/members/" + admin + "/activity";
        var history = path + "/history";
        changeRules(admin, memberRole, Map.of("projectAccess",
                group(rule("VIEW_MEMBER_ACTIVITY", "PROJECT", project))), 200);
        request(member, get(history), 403);
        var page = request(member, get(activity + "?eventType=PROJECT_CREATED"), 200);
        assertThat(page.get("total").asInt()).isOne();
        assertThat(page.at("/items/0/actor/id").asString()).isEqualTo(admin.toString());
        var empty = request(member, get(path + "/members/" + member + "/activity"), 200);
        assertThat(empty.at("/items").size()).isZero();
        assertThat(empty.get("total").asInt()).isZero();
        request(member, get(activity + "?actorId=" + member), 400);
        var outsider = user();
        request(outsider, get(activity), 404);
        request(outsider, get(history), 404);
        var missing = request(member, get(path + "/members/" + outsider + "/activity"), 404);
        assertThat(missing.get("code").asString()).isEqualTo("MEMBER_NOT_FOUND");
        changeRules(admin, memberRole, Map.of("projectAccess",
                group(rule("VIEW_PROJECT_HISTORY", "PROJECT", project))), 200);
        request(member, get(activity), 403);
        assertThat(request(member, get(history), 200).get("total").asInt()).isEqualTo(3);
    }

    @Test
    void deletionRequiresAuthorityOverEveryGrantAndPreservesTheRoleSnapshot() throws Exception {
        var role = createRole(Map.of("name", "Reviewer", "permissions", Map.of(
                "tasks", group(rule("EDIT_TASK", "PROJECT", project)))), 201);
        var url = path + "/roles/" + role.get("id").asString();
        request(member, delete(url), 403);
        var create = rule("CREATE_ROLE", "PROJECT", project);
        changeRules(admin, memberRole, Map.of("projectAndMembers", group(create)), 200);
        request(member, delete(url), 403);
        changeRules(admin, memberRole, Map.of("projectAndMembers",
                group(create, rule("MANAGE_TASK_PERMISSIONS", "PROJECT", project))), 200);
        request(member, delete(url), 204);
        request(admin, delete(url), 404);
        var page = request(admin, get(path + "/history?eventType=ROLE_DELETED"), 200);
        assertThat(page.get("total").asInt()).isOne();
        var event = page.at("/items/0");
        assertThat(event.get("objectId")).isEqualTo(role.get("id"));
        assertThat(event.get("objectName").asString()).isEqualTo("Reviewer");
        assertThat(event.at("/actor/id").asString()).isEqualTo(member.toString());
        assertThat(event.at("/changes/2/oldValue")).isEqualTo(role.get("permissions"));
    }

    @Test
    void protectsSystemAssignedAndInvitedRolesUntilTheyAreUnused() throws Exception {
        var system = request(admin, delete(path + "/roles/" + memberRole), 403);
        assertThat(system.get("code").asString()).isEqualTo("SYSTEM_ROLE_IMMUTABLE");
        var role = createRole(Map.of("name", "QA", "userIds", List.of(member)), 201);
        var id = UUID.fromString(role.get("id").asString());
        var url = path + "/roles/" + id;
        var other = createProject(admin).get("id").asString();
        request(admin, delete("/api/projects/" + other + "/roles/" + id), 404);
        assertThat(request(admin, delete(url), 409).get("code").asString()).isEqualTo("ROLE_IN_USE");
        assign(admin, member, memberRole, 200);
        var guest = user();
        jdbc.update("""
                INSERT INTO project_invitations (id, project_id, invitee_id, initiator_id, email, role_id, role_name,
                    token_hash, status, delivery_status, created_at, expires_at)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, 'QA', ?, 'PENDING', 'SENT', now(), now() + interval '7 days')
                """, project, guest, admin, guest + "@example.com", id, UUID.randomUUID().toString());
        var count = eventCount();
        assertThat(request(admin, delete(url), 409).get("code").asString()).isEqualTo("ROLE_IN_USE");
        assertThat(eventCount()).isEqualTo(count);
        jdbc.update("UPDATE project_invitations SET expires_at = now() - interval '1 second' WHERE role_id = ?", id);
        request(admin, delete(url), 204);
        assertThat(jdbc.queryForObject("SELECT status FROM project_invitations WHERE role_id = ?", String.class, id))
                .isEqualTo("EXPIRED");
    }

    @Test
    void failedDeletionEventRestoresTheRoleAndItsPermissions() throws Exception {
        var role = createRole(Map.of("name", "QA", "permissions", Map.of(
                "tasks", group(rule("EDIT_TASK", "PROJECT", project)))), 201);
        var count = eventCount();
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("History unavailable");
        }).when(events).append(any());
        request(admin, delete(path + "/roles/" + role.get("id").asString()), 500);
        var roles = request(admin, get(path + "/roles"), 200).get("items");
        assertThat(roles.valueStream().toList()).contains(role);
        assertThat(eventCount()).isEqualTo(count);
    }

    private Map<String, ?> rule(String action, String scope, Object id) {
        return Map.of("action", action, "scopeType", scope, "scopeId", id);
    }

    private Map<String, ?> group(Object... rules) {
        return Map.of("rules", List.of(rules));
    }

    private JsonNode changeRules(UUID actor, UUID roleId, Map<String, ?> permissions, int status) throws Exception {
        return request(actor, patch(path + "/roles/" + roleId).contentType("application/json")
                .content(json.writeValueAsString(Map.of("permissions", permissions))), status);
    }

    private int demoteSelf(CyclicBarrier start, UUID actor) throws Exception {
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        var request = patch(path + "/members/" + actor).contentType("application/json")
                .content(json.writeValueAsString(Map.of("roleId", memberRole)))
                .with(authentication(auth)).with(csrf().asHeader());
        start.await(10, TimeUnit.SECONDS);
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private void assertUnchanged() {
        assertThat(roleOf(member)).isEqualTo(memberRole);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM roles WHERE project_id = ?", Long.class, project))
                .isEqualTo(2);
        assertThat(eventCount()).isOne();
    }

    private long eventCount() {
        return jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ?", Long.class, project);
    }

    private UUID roleOf(UUID user) {
        return jdbc.queryForObject("SELECT role_id FROM project_members WHERE project_id = ? AND user_id = ?",
                UUID.class, project, user);
    }

    private JsonNode createRole(Map<String, ?> fields, int status) throws Exception {
        return request(admin, post(path + "/roles").contentType("application/json")
                .content(json.writeValueAsString(fields)), status);
    }

    private JsonNode assign(UUID actor, UUID target, UUID role, int status) throws Exception {
        return request(actor, patch(path + "/members/" + target).contentType("application/json")
                .content(json.writeValueAsString(Map.of("roleId", role))), status);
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
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        var response = mvc.perform(request.with(authentication(auth)).with(csrf().asHeader())).andReturn().getResponse();
        var body = response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        return body.isEmpty() ? json.nullNode() : json.readTree(body);
    }
}
