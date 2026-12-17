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
