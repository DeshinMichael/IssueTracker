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

    @Test
    void defaultsToFiftyCommentsFromTheBeginning() throws Exception {
        jdbc.update("""
                INSERT INTO task_comments (task_id, author_id, text, created_at)
                SELECT ?, ?, n::text, now() + n * interval '1 second' FROM generate_series(1, 51) AS n
                """, task, owner);
        var page = request(owner, get(url), 200);
        assertThat(page.get("total").asInt()).isEqualTo(51);
        assertThat(page.get("items").size()).isEqualTo(50);
        assertThat(page.at("/items/0/text").asString()).isEqualTo("1");
        assertThat(page.at("/items/49/text").asString()).isEqualTo("50");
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

    @ParameterizedTest
    @ValueSource(strings = {"PROJECT", "COLUMN", "TASK"})
    void checksScopeAndUserRestrictionsOnEveryWrite(String scope) throws Exception {
        var member = member();
        var other = member();
        var scopeId = switch (scope) {
            case "PROJECT" -> project;
            case "COLUMN" -> jdbc.queryForObject("SELECT column_id FROM tasks WHERE id = ?", UUID.class, task);
            default -> task;
        };
        request(member, get(url), 200);
        error(member, add("denied"), 403, "FORBIDDEN");
        grant(scope, scopeId, member);
        error(other, add("denied"), 403, "FORBIDDEN");
        var item = request(member, add("first"), 201);
        var path = url + "/" + item.get("id").asString();
        request(member, edit(path), 200);
        jdbc.update("DELETE FROM permission_rules WHERE role_id IN (SELECT id FROM roles WHERE project_id = ?)", project);
        error(member, edit(path), 403, "FORBIDDEN");
        error(member, delete(path), 403, "FORBIDDEN");
        assertThat(request(other, get(url), 200).at("/items/0/text").asString()).isEqualTo("second");
        assertThat(events()).isEqualTo(2);
        grant(scope, scopeId, member);
        request(member, delete(path), 204);
    }

    @Test
    void adminCanDeleteButCannotEditAnotherAuthorsComment() throws Exception {
        var member = member();
        var other = member();
        grant("PROJECT", project, member, other);
        var item = request(member, add("original"), 201);
        var path = url + "/" + item.get("id").asString();
        error(other, edit(path), 403, "FORBIDDEN");
        error(other, delete(path), 403, "FORBIDDEN");
        error(owner, edit(path), 403, "FORBIDDEN");
        assertThat(events()).isOne();
        request(owner, delete(path), 204);
        assertThat(jdbc.queryForObject("""
                SELECT actor_id FROM activity_events WHERE task_id = ? AND event_type = 'COMMENT_DELETED'
                """, UUID.class, task)).isEqualTo(owner);
    }

    @Test
    void refusesGrantsForOtherTasksAndColumns() throws Exception {
        var member = member();
        grant("TASK", createTask(), member);
        grant("COLUMN", jdbc.queryForObject("""
                SELECT c.id FROM workflow_columns c JOIN tasks t ON t.workflow_id = c.workflow_id
                WHERE t.id = ? AND c.id <> t.column_id LIMIT 1
                """, UUID.class, task), member);
        error(member, add("denied"), 403, "FORBIDDEN");
        assertThat(events()).isZero();
    }

    @Test
    void rollsBackEachWriteWhenHistoryFails() throws Exception {
        var original = request(owner, add("first"), 201);
        var path = url + "/" + original.get("id").asString();
        jdbc.execute("""
                ALTER TABLE activity_events ADD CONSTRAINT reject_comment_history
                CHECK (event_type NOT LIKE 'COMMENT_%') NOT VALID
                """);
        try {
            error(owner, add("another"), 500, "INTERNAL_ERROR");
            error(owner, edit(path), 500, "INTERNAL_ERROR");
            error(owner, delete(path), 500, "INTERNAL_ERROR");
        } finally {
            jdbc.execute("ALTER TABLE activity_events DROP CONSTRAINT reject_comment_history");
        }
        assertThat(jdbc.queryForObject("SELECT board_version FROM projects WHERE id = ?", Long.class, project)).isEqualTo(2);
        var page = request(owner, get(url), 200);
        assertThat(page.get("total").asInt()).isOne();
        assertThat(page.at("/items/0")).isEqualTo(original);
        assertThat(events()).isOne();
    }

    @Test
    void rejectsWritesAcrossProjectsWithoutChangingEitherHistory() throws Exception {
        var item = request(owner, add("first"), 201);
        var other = createProject();
        var foreign = url.replace(project.toString(), other.toString());
        var path = foreign + "/" + item.get("id").asString();
        error(owner, post(foreign).contentType("application/json").content("{\"text\":\"test\"}"),
                404, "TASK_NOT_FOUND");
        error(owner, edit(path), 404, "TASK_NOT_FOUND");
        error(owner, delete(path), 404, "TASK_NOT_FOUND");
        assertThat(request(owner, get(url), 200).at("/items/0")).isEqualTo(item);
        assertThat(events()).isOne();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ? AND task_id IS NOT NULL",
                Integer.class, other)).isZero();
    }

    private UUID member() {
        var id = user();
        jdbc.update("""
                INSERT INTO project_members (project_id, user_id, role_id)
                SELECT project_id, ?, id FROM roles WHERE project_id = ? AND NOT has_all_permissions
                """, id, project);
        return id;
    }

    private void grant(String scope, UUID scopeId, UUID... users) {
        jdbc.update("""
                INSERT INTO permission_rules (role_id, action, scope_type, scope_id, user_restrictions)
                SELECT id, 'COMMENT_TASK', ?, ?, ? FROM roles WHERE project_id = ? AND NOT has_all_permissions
                """, scope, scopeId, users, project);
    }

    private int events() {
        return jdbc.queryForObject("""
                SELECT count(*) FROM activity_events WHERE task_id = ? AND event_type LIKE 'COMMENT_%'
                """, Integer.class, task);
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
