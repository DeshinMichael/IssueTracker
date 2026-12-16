package ru.nsu.issuetracker;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
class RoleApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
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
