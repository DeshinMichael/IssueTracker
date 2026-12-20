package ru.nsu.issuetracker;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
class TaskBoardApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    MockMvc mvc;
    UUID owner;
    UUID project;
    String path;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("TRUNCATE TABLE projects CASCADE");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        owner = user();
        project = createProject();
        path = "/api/projects/" + project;
    }

    @Test
    void searchesLiteralSubstringsInTitleAndDescriptionIgnoringCase() throws Exception {
        create(Map.of("title", "Fix LOGIN"));
        create(Map.of("title", "Form", "description", "Login 50%_done"));
        create(Map.of("title", "Other", "description", "50xxdone"));
        create(Map.of("title", "Проверка поиска"));
        assertTitles("?search=ПОИСК", "Проверка поиска");
        assertTitles("?search=%20logIN%20", "Fix LOGIN", "Form");
        assertTitles("?search=%25_", "Form");
        assertTitles("?search=50%25_done", "Form");
    }

    @Test
    void filtersPrioritiesAndAssigneesIncludingUnassigned() throws Exception {
        var member = addMember();
        create(Map.of("title", "Both", "priority", "HIGH", "assigneeIds", List.of(owner, member)));
        create(Map.of("title", "Member", "priority", "CRITICAL", "assigneeIds", List.of(member)));
        create(Map.of("title", "Open"));
        assertTitles("?priority=HIGH,CRITICAL", "Both", "Member");
        assertTitles("?assigneeId=" + owner, "Both");
        assertTitles("?assigneeId=" + member + "," + owner, "Both", "Member");
        assertTitles("?assigneeId=unassigned", "Open");
        assertTitles("?assigneeId=" + owner + ",unassigned", "Both", "Open");
    }

    @Test
    void matchesRepeatedCaseSensitiveTagsAndKeepsCommas() throws Exception {
        create(Map.of("title", "Both", "tags", List.of("backend", "UI,UX")));
        create(Map.of("title", "Single", "tags", List.of("backend")));
        create(Map.of("title", "Other", "tags", List.of("Backend", "UI", "UX")));
        assertTitles("?tag=UI%2CUX", "Both");
        assertTitles("?tag=backend&tag=UI%2CUX", "Both", "Single");
        assertTitles("?tag=backend&tag=UI%2CUX&tag=backend&tagMode=ALL", "Both");
        assertTitles("?tag=Backend&tagMode=ANY", "Other");
    }

    @Test
    void comparesInclusiveUtcBoundsAtDatabasePrecisionAndExcludesMissingDeadlines() throws Exception {
        var deadline = "2020-01-01T10:00:00.123456Z";
        create(Map.of("title", "Past", "dueDate", deadline));
        create(Map.of("title", "Future", "dueDate", "2100-01-01T00:00:00Z"));
        create(Map.of("title", "None"));
        assertTitles("?dueAfter=" + deadline + "&dueBefore=" + deadline, "Past");
        assertTitles("?dueAfter=2020-01-01T10:00:00.123456001Z", "Future");
        assertTitles("?dueBefore=2020-01-01T10:00:00.123455999Z");
        assertTitles("?overdue=true", "Past");
        assertTitles("?overdue=false", "Past", "Future", "None");
    }

    @Test
    void returnsTheContractErrorForInvalidParameters() throws Exception {
        var error = request(owner, get(path + "/board?priority=urgent"), 400);
        assertThat(error.get("code").asString()).isEqualTo("INVALID_REQUEST");
    }

    @ParameterizedTest
    @CsvSource({
            "position,  C A D B, B D A C",
            "priority,  D C B A, A B C D",
            "dueDate,   B C D A, D C B A",
            "createdAt, D A C B, B C A D",
            "updatedAt, A C B D, D B C A",
            "title,     A B C D, D C B A"
    })
    void sortsBothWaysWithinColumns(String field, String ascending, String descending) throws Exception {
        create(Map.of("title", "C", "priority", "NORMAL", "dueDate", "2026-01-02T00:00:00Z"));
        create(Map.of("title", "A", "priority", "CRITICAL"));
        create(Map.of("title", "D", "priority", "LOW", "dueDate", "2026-01-03T00:00:00Z"));
        create(Map.of("title", "B", "priority", "HIGH", "dueDate", "2026-01-01T00:00:00Z"));
        create(Map.of("title", "E", "assigneeIds", List.of(owner)));
        var next = board("").get("workflow").get("columns").get(1).get("id").asString();
        jdbc.update("UPDATE tasks SET column_id = ?, position = 0 WHERE project_id = ? AND title = 'E'",
                UUID.fromString(next), project);
        jdbc.update("""
                UPDATE tasks SET created_at = date '2025-01-01' + CASE title
                    WHEN 'C' THEN 3 WHEN 'A' THEN 2 WHEN 'D' THEN 1 ELSE 4 END,
                    updated_at = date '2025-01-01' + CASE title
                    WHEN 'C' THEN 6 WHEN 'A' THEN 5 WHEN 'D' THEN 8 ELSE 7 END
                WHERE project_id = ?
                """, project);
        assertTitles("?sortBy=" + field + "&sortOrder=ASC", (ascending + " E").split(" "));
        assertTitles("?sortBy=" + field + "&sortOrder=DESC", (descending + " E").split(" "));
        var filtered = "?assigneeId=unassigned&sortBy=" + field;
        assertTitles(filtered + "&sortOrder=ASC", ascending.split(" "));
        assertTitles(filtered + "&sortOrder=DESC", descending.split(" "));
    }

    @Test
    void breaksDescendingTiesByAscendingCreationTimeThenId() throws Exception {
        create(Map.of("title", "Late"));
        create(Map.of("title", "First"));
        create(Map.of("title", "Second"));
        jdbc.update("UPDATE tasks SET created_at = '2020-01-01' WHERE project_id = ? AND position > 0", project);
        var expected = jdbc.queryForList("SELECT title FROM tasks WHERE project_id = ? ORDER BY created_at, id",
                String.class, project);
        assertTitles("?sortBy=priority&sortOrder=DESC", expected.toArray(String[]::new));
    }

    @Test
    void combinesConditionsWithoutTrimmingCardDataAndResetsToOriginalBoard() throws Exception {
        var member = addMember();
        create(Map.of("title", "Fix login", "priority", "HIGH", "dueDate", "2020-03-01T00:00:00Z",
                "assigneeIds", List.of(owner, member), "tags", List.of("api", "web", "extra")));
        create(Map.of("title", "Fix form", "priority", "CRITICAL", "dueDate", "2020-02-01T00:00:00Z",
                "tags", List.of("api", "web")));
        create(Map.of("title", "Fix other", "priority", "HIGH", "dueDate", "2020-02-01T00:00:00Z",
                "tags", List.of("api")));
        create(Map.of("title", "Fix later", "priority", "LOW", "dueDate", "2020-02-01T00:00:00Z",
                "tags", List.of("api", "web")));
        var original = board("");
        var query = "?search=fix&priority=HIGH,CRITICAL&assigneeId=" + owner + ",unassigned"
                + "&tag=api&tag=web&tagMode=ALL&dueAfter=2020-01-01T00:00:00Z&dueBefore=2020-03-01T00:00:00Z"
                + "&overdue=true&sortBy=priority&sortOrder=DESC";
        var filtered = board(query);
        assertThat(filtered.get("tasks").valueStream())
                .containsExactly(original.get("tasks").get(1), original.get("tasks").get(0));
        assertThat(filtered.get("workflow")).isEqualTo(original.get("workflow"));
        var empty = board("?tag=missing");
        assertThat(empty.get("tasks").isArray()).isTrue();
        assertThat(empty.get("tasks").isEmpty()).isTrue();
        assertThat(empty.get("workflow")).isEqualTo(original.get("workflow"));
        assertThat(board("")).isEqualTo(original);
    }

    @Test
    void restrictsResultsToTheRequestedProjectAndItsCurrentMembers() throws Exception {
        var member = addMember();
        create(Map.of("title", "Local", "tags", List.of("api")));
        var other = createProject();
        request(owner, post("/api/projects/" + other + "/tasks").contentType("application/json")
                .content(json.writeValueAsString(Map.of("title", "Foreign", "tags", List.of("api")))), 201);
        var query = "?tag=api&assigneeId=unassigned&sortBy=title";
        assertTitles(query, "Local");
        var visible = request(member, get(path + "/board" + query), 200);
        assertThat(visible.get("tasks")).isEqualTo(board(query).get("tasks"));
        jdbc.update("DELETE FROM project_members WHERE project_id = ? AND user_id = ?", project, member);
        var denied = request(member, get(path + "/board" + query), 404);
        assertThat(denied.get("code").asString()).isEqualTo("PROJECT_NOT_FOUND");
    }

    @Test
    void matchesOnlyTheSameUserAndNormalizedQuery() throws Exception {
        var member = addMember();
        var other = addMember();
        var query = "?tag=api&tag=web&priority=HIGH,LOW";
        var tag = poll(member, query, null, 200).getHeader("ETag");
        var equivalent = "?priority=LOW,HIGH,LOW&tag=web&tag=api&tag=web&sortBy=position&overdue=false";
        poll(member, equivalent, tag, 304);
        poll(member, query, "\"old\", " + tag.substring(2), 304);
        poll(member, query, "*", 304);
        poll(other, query, tag, 200);
        poll(member, query + "&sortOrder=DESC", tag, 200);
        poll(member, "?tag=api%2C%20web&priority=HIGH,LOW", tag, 200);
        poll(member, "?priority=INVALID", tag, 400);
    }

    @Test
    void overdueMembershipChangesAtTheDeadlineWithoutChangingRevision() throws Exception {
        var deadline = Instant.parse("2030-01-01T00:00:00Z");
        var pastDeadline = deadline.plusNanos(1);
        create(Map.of("title", "Due", "dueDate", deadline.toString()));
        var query = "?overdue=true";
        try (var clock = mockStatic(Instant.class, CALLS_REAL_METHODS)) {
            clock.when(Instant::now).thenReturn(deadline);
            var first = poll(owner, query, null, 200);
            var tag = first.getHeader("ETag");
            assertThat(json.readTree(first.getContentAsByteArray()).get("tasks").isEmpty()).isTrue();
            poll(owner, query, tag, 304);
            clock.when(Instant::now).thenReturn(pastDeadline);
            var changed = poll(owner, query, tag, 200);
            assertThat(changed.getHeader("X-Board-Version")).isEqualTo(first.getHeader("X-Board-Version"));
            assertThat(json.readTree(changed.getContentAsByteArray()).at("/tasks/0/title").asString()).isEqualTo("Due");
            poll(owner, query, changed.getHeader("ETag"), 304);
        }
    }

    @Test
    void neverReusesCachedDataAfterRemovalOrProjectDeletion() throws Exception {
        var member = addMember();
        create(Map.of("title", "Private", "assigneeIds", List.of(member)));
        var tag = poll(member, "", null, 200).getHeader("ETag");
        request(owner, delete(path + "/members/" + member), 204);
        var removed = poll(member, "", tag, 404);
        assertThat(removed.getHeader("ETag")).isNull();
        assertThat(removed.getHeader("X-Board-Version")).isNull();
        assertThat(removed.getContentAsString()).contains("PROJECT_NOT_FOUND").doesNotContain("Private");
        poll(member, "", "*", 404);
        var current = poll(owner, "", null, 200);
        assertThat(current.getHeader("X-Board-Version")).isEqualTo("2");
        request(owner, delete(path).contentType("application/json").content("{\"confirmationName\":\"Board\"}"), 204);
        poll(owner, "", current.getHeader("ETag"), 404);
    }

    @Test
    void invalidatesTheBoardForCommentsAndWorkflowChangesOnlyWhenSaved() throws Exception {
        var member = addMember();
        var task = create(Map.of("title", "Task"));
        var comments = path + "/tasks/" + task.get("id").asString() + "/comments";
        var first = poll(member, "", null, 200);
        var comment = request(owner, post(comments).contentType("application/json").content("{\"text\":\"Hi\"}"), 201);
        var second = poll(member, "", first.getHeader("ETag"), 200);
        assertThat(second.getHeader("X-Board-Version")).isEqualTo("2");
        assertThat(second.getContentAsString()).isEqualTo(first.getContentAsString());
        assertThat(request(member, get(comments), 200).at("/items/0")).isEqualTo(comment);
        request(owner, patch(comments + "/" + comment.get("id").asString())
                .contentType("application/json").content("{\"text\":\" Hi \"}"), 200);
        poll(member, "", second.getHeader("ETag"), 304);
        request(owner, post(path + "/workflow/columns").contentType("application/json")
                .content("{\"name\":\"Release\"}"), 201);
        var third = poll(member, "", second.getHeader("ETag"), 200);
        assertThat(third.getHeader("X-Board-Version")).isEqualTo("3");
        assertThat(third.getContentAsString()).contains("Release");
    }

    @Test
    void refreshesPermissionsForTheSameRoleAndIgnoresRepeatedGrants() throws Exception {
        var member = addMember();
        var first = poll(member, "", null, 200);
        var role = json.readTree(first.getContentAsByteArray()).at("/project/currentUserRole/id").asString();
        var change = Map.of("action", "CREATE_TASK", "scopeType", "PROJECT", "scopeId", project);
        var permissions = Map.of("tasks", Map.of("rules", List.of(change)));
        var input = json.writeValueAsString(Map.of("permissions", permissions));
        request(owner, patch(path + "/roles/" + role).contentType("application/json").content(input), 200);
        var granted = poll(member, "", first.getHeader("ETag"), 200);
        assertThat(granted.getHeader("X-Board-Version")).isEqualTo("1");
        request(owner, patch(path + "/roles/" + role).contentType("application/json").content(input), 200);
        poll(member, "", granted.getHeader("ETag"), 304);
    }

    private MockHttpServletResponse poll(UUID actor, String query, String tag, int status) throws Exception {
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        var request = get(URI.create(path + "/board" + query)).with(authentication(auth));
        if (tag != null) {
            request.header("If-None-Match", tag);
        }
        var response = mvc.perform(request).andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
        return response;
    }

    private UUID user() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Member')", id);
        return id;
    }

    private UUID addMember() {
        var member = user();
        jdbc.update("""
                INSERT INTO project_members (project_id, user_id, role_id)
                SELECT project_id, ?, id FROM roles WHERE project_id = ? AND NOT has_all_permissions
                """, member, project);
        return member;
    }

    private UUID createProject() throws Exception {
        var response = request(owner, post("/api/projects").contentType("application/json")
                .content("{\"name\":\"Board\"}"), 201);
        return UUID.fromString(response.get("id").asString());
    }

    private JsonNode create(Map<String, ?> input) throws Exception {
        return request(owner, post(path + "/tasks").contentType("application/json")
                .content(json.writeValueAsString(input)), 201);
    }

    private JsonNode board(String query) throws Exception {
        return request(owner, get(URI.create(path + "/board" + query)), 200);
    }

    private void assertTitles(String query, String... titles) throws Exception {
        assertThat(board(query).get("tasks").valueStream().map(task -> task.get("title").asString()))
                .as(query).containsExactly(titles);
    }

    private JsonNode request(UUID actor, MockHttpServletRequestBuilder request, int status) throws Exception {
        var auth = UsernamePasswordAuthenticationToken.authenticated(actor, null, List.of());
        var response = mvc.perform(request.with(authentication(auth)).with(csrf().asHeader())).andReturn().getResponse();
        var body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(status);
        return body.isEmpty() ? null : json.readTree(body);
    }
}
