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
        return json.readTree(body);
    }
}
