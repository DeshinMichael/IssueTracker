package ru.nsu.issuetracker;

import java.nio.charset.StandardCharsets;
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
class CommentApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    MockMvc mvc;
    UUID owner;
    UUID project;
    UUID task;
    String url;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        owner = user();
        project = createProject();
        task = createTask();
        url = "/api/projects/" + project + "/tasks/" + task + "/comments";
    }

    @Test
    void listsOnlyTaskCommentsWithStableOrderAndTotalBeyondLastPage() throws Exception {
        var other = createTask();
        jdbc.update("""
                INSERT INTO task_comments (id, task_id, author_id, text, created_at)
                VALUES ('ffffffff-ffff-ffff-ffff-ffffffffffff', ?, ?, 'second', now()),
                       ('12345678-0000-0000-0000-000000000001', ?, ?, 'first', now()),
                       (gen_random_uuid(), ?, ?, 'earliest', now() - interval '1 day'),
                       (gen_random_uuid(), ?, ?, 'other', now())
                """, task, owner, task, owner, task, owner, other, owner);
        var page = request(owner, get(url + "?offset=1&limit=1"), 200);
        assertThat(page.get("total").asInt()).isEqualTo(3);
        assertThat(page.get("items").size()).isOne();
        var item = page.at("/items/0");
        assertThat(item.get("text").asString()).isEqualTo("first");
        assertThat(item.at("/author/name").asString()).isEqualTo("Member");
        var end = request(owner, get(url + "?offset=3"), 200);
        assertThat(end.get("items").size()).isZero();
        assertThat(end.get("total").asInt()).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"limit=0", "limit=101", "offset=-1", "offset=x", "limit=1&limit=2", "unknown=1"})
    void rejectsInvalidPagination(String query) throws Exception {
        error(owner, get(url + "?" + query), 400, "INVALID_REQUEST");
    }

    @Test
    void requiresProjectMembershipAndMatchingTask() throws Exception {
        error(user(), get(url), 404, "PROJECT_NOT_FOUND");
        error(owner, get(url.replace(project.toString(), createProject().toString())), 404, "TASK_NOT_FOUND");
    }

    @Test
    void createsAndRecordsMaximumLengthTextWithoutTruncation() throws Exception {
        var text = "😀".repeat(5000);
        var item = request(owner, add(" " + text + " "), 201);
        assertThat(item.get("text").asString()).isEqualTo(text);
        assertThat(item.at("/author/id").asString()).isEqualTo(owner.toString());
        assertThat(item.get("taskId").asString()).isEqualTo(task.toString());
        assertThat(item.get("isEdited").asBoolean()).isFalse();
        assertThat(item.get("createdAt")).isEqualTo(item.get("updatedAt"));
        assertThat(request(owner, get(url), 200).at("/items/0")).isEqualTo(item);
        assertThat(jdbc.queryForObject("""
                SELECT object_name FROM activity_events
                WHERE project_id = ? AND task_id = ? AND actor_id = ? AND object_id = ? AND event_type = 'COMMENT_ADDED'
                """, String.class, project, task, owner, UUID.fromString(item.get("id").asString()))).isEqualTo(text);
    }

    @Test
    void rejectsBlankOversizedAndMalformedInput() throws Exception {
        error(owner, add("  "), 400, "VALIDATION_ERROR");
        error(owner, add("😀".repeat(5001)), 400, "VALIDATION_ERROR");
        error(owner, post(url).contentType("application/json").content("{\"text\":123}"), 400, "INVALID_REQUEST");
        assertThat(request(owner, get(url), 200).get("total").asInt()).isZero();
    }

    @Test
    void updatesAndDeletesWithHistorySnapshots() throws Exception {
        var initial = request(owner, add("first"), 201);
        var id = UUID.fromString(initial.get("id").asString());
        var path = url + "/" + id;
        var updated = request(owner, edit(path), 200);
        assertThat(updated.get("isEdited").asBoolean()).isTrue();
        assertThat(updated.get("text").asString()).isEqualTo("second");
        assertThat(updated.get("createdAt")).isEqualTo(initial.get("createdAt"));
        assertThat(updated.get("updatedAt")).isNotEqualTo(initial.get("updatedAt"));
        assertThat(request(owner, get(url), 200).at("/items/0")).isEqualTo(updated);
        request(owner, delete(path), 204);
        assertThat(request(owner, get(url), 200).get("total").asInt()).isZero();
        error(owner, delete(path), 404, "COMMENT_NOT_FOUND");
        assertThat(jdbc.queryForList("""
                SELECT event_type || ':' || object_name FROM activity_events WHERE task_id = ? AND object_id = ?
                """, String.class, task, id)).containsExactlyInAnyOrder(
                "COMMENT_ADDED:first", "COMMENT_UPDATED:second", "COMMENT_DELETED:second");
    }

    @Test
    void cannotModifyACommentThroughAnotherTask() throws Exception {
        var item = request(owner, add("first"), 201);
        var path = url.replace(task.toString(), createTask().toString()) + "/" + item.get("id").asString();
        error(owner, edit(path), 404, "COMMENT_NOT_FOUND");
        error(owner, delete(path), 404, "COMMENT_NOT_FOUND");
        assertThat(request(owner, get(url), 200).at("/items/0")).isEqualTo(item);
    }

    private MockHttpServletRequestBuilder edit(String path) {
        return patch(path).contentType("application/json").content("{\"text\":\" second \"}");
    }

    private MockHttpServletRequestBuilder add(String text) {
        return post(url).contentType("application/json").content(json.writeValueAsString(Map.of("text", text)));
    }

    private UUID user() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Member')", id);
        return id;
    }

    private UUID createProject() throws Exception {
        var response = request(owner, post("/api/projects").contentType("application/json")
                .content("{\"name\":\"Comments\"}"), 201);
        return UUID.fromString(response.get("id").asString());
    }

    private UUID createTask() throws Exception {
        var response = request(owner, post("/api/projects/" + project + "/tasks").contentType("application/json")
                .content("{\"title\":\"Test\"}"), 201);
        return UUID.fromString(response.get("id").asString());
    }

    private JsonNode request(UUID actor, MockHttpServletRequestBuilder request, int status) throws Exception {
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        var response = mvc.perform(request.with(authentication(auth)).with(csrf().asHeader())).andReturn().getResponse();
        var body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        return body.isEmpty() ? json.nullNode() : json.readTree(body);
    }

    private void error(UUID actor, MockHttpServletRequestBuilder request, int status, String code) throws Exception {
        assertThat(request(actor, request, status).get("code").asString()).isEqualTo(code);
    }
}
