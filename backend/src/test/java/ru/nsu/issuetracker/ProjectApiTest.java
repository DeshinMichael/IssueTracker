package ru.nsu.issuetracker;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import ru.nsu.issuetracker.project.membership.entity.ProjectMember;
import ru.nsu.issuetracker.project.membership.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.project.management.repository.ProjectDeletionRepository;
import ru.nsu.issuetracker.project.management.repository.ProjectRepository;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "issuetracker.local.enabled=true",
        "issuetracker.local.user-id=00000000-0000-0000-0000-000000000555"
})
class ProjectApiTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired ProjectRepository projects;
    @MockitoSpyBean ProjectMemberRepository members;
    @MockitoSpyBean ProjectDeletionRepository deletion;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE TABLE projects CASCADE");
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void createsCompleteProjectAndReturnsLocation() throws Exception {
        var response = mvc.perform(post("/api/projects").contentType("application/json")
                        .content("""
                                {"name":"  Учебный проект  ","description":"  Описание  "}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Учебный проект"))
                .andExpect(jsonPath("$.description").value("Описание"))
                .andExpect(jsonPath("$.boardType").doesNotExist())
                .andExpect(jsonPath("$.currentUserRole.name").value("Администратор"))
                .andExpect(jsonPath("$.currentUserRole.id").isNotEmpty())
                .andExpect(jsonPath("$.currentUserRole.hasAllPermissions").value(true))
                .andReturn().getResponse();
        var body = json.readTree(response.getContentAsString());
        var id = UUID.fromString(body.get("id").asString());
        assertThat(response.getHeader("Location")).isEqualTo("/api/projects/" + id + "/board");
        assertThat(java.time.Instant.parse(body.get("createdAt").asString())).isNotNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM workflows WHERE project_id = ?", Long.class, id))
                .isEqualTo(1L);
        assertThat(jdbc.queryForList("SELECT name FROM workflow_columns ORDER BY position", String.class))
                .containsExactly("Запланировано", "В работе", "Завершено");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transitions WHERE kind = 'FORWARD'", Long.class))
                .isEqualTo(2L);
        assertThat(jdbc.queryForObject("""
                SELECT c.position FROM workflows w JOIN workflow_columns c ON c.id = w.start_column_id
                WHERE w.project_id = ?
                """, Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT user_id FROM project_members WHERE project_id = ?", UUID.class, id))
                .isEqualTo(UUID.fromString("00000000-0000-0000-0000-000000000555"));
    }

    @Test
    void rollsBackRowsAlreadyWrittenWhenMembershipFails() throws Exception {
        var flushed = new java.util.concurrent.atomic.AtomicBoolean();
        doAnswer(invocation -> {
            projects.flush();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM projects", Long.class)).isEqualTo(1L);
            flushed.set(true);
            throw new IllegalStateException("Simulated failure after database writes");
        }).when(members).save(any(ProjectMember.class));

        mvc.perform(post("/api/projects").contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", "Rollback"))))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
        assertThat(flushed).isTrue();
        for (var table : new String[]{"projects", "workflows", "workflow_columns", "transitions", "roles", "project_members"}) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).as(table).isZero();
        }
    }

    @Test
    void rejectsUnknownFieldsAndWrongTypesBeforeWriting() throws Exception {
        for (var request : new String[]{
                "{\"name\":\"Test\",\"ownerId\":\"ignored\"}",
                "{\"name\":42}"}) {
            mvc.perform(post("/api/projects").contentType("application/json").content(request))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.fieldErrors").isEmpty());
        }
        assertThat(projects.count()).isZero();
    }

    @Test
    void returnsEmptyProjectList() throws Exception {
        mvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void listsMembershipProjectsWithStableSorting() throws Exception {
        var older = createProject("Same name");
        var first = createProject("Same name");
        var second = createProject("Same name");
        var hidden = createProject("Hidden");
        jdbc.update("DELETE FROM project_members WHERE project_id = ?", hidden);
        jdbc.update("UPDATE projects SET created_at = '2026-11-23T12:00:00Z' WHERE id = ?", older);
        jdbc.update("UPDATE projects SET created_at = '2026-11-24T12:00:00Z' WHERE id IN (?, ?)", first, second);
        var tied = java.util.stream.Stream.of(first.toString(), second.toString()).sorted(java.util.Comparator.reverseOrder()).toList();

        mvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].id").value(tied.get(0)))
                .andExpect(jsonPath("$.items[1].id").value(tied.get(1)))
                .andExpect(jsonPath("$.items[2].id").value(older.toString()))
                .andExpect(jsonPath("$.items[0].currentUserRole.name").value("Администратор"));
    }

    @Test
    void readsSavedBoardWithOrderedColumnsAndTransitions() throws Exception {
        var id = createProject("Board");
        var response = mvc.perform(get("/api/projects/{id}/board", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.project.id").value(id.toString()))
                .andExpect(jsonPath("$.workflow.columns[0].name").value("Запланировано"))
                .andExpect(jsonPath("$.workflow.columns[1].name").value("В работе"))
                .andExpect(jsonPath("$.workflow.columns[2].name").value("Завершено"))
                .andExpect(jsonPath("$.workflow.transitions.length()").value(2))
                .andExpect(jsonPath("$.tasks").isEmpty())
                .andReturn().getResponse();
        var workflow = json.readTree(response.getContentAsString()).get("workflow");
        var boardColumns = workflow.get("columns");
        assertThat(workflow.get("startColumnId").asString()).isEqualTo(boardColumns.get(0).get("id").asString());
        for (int position = 0; position < 2; position++) {
            var transition = workflow.get("transitions").get(position);
            assertThat(transition.get("sourceId").asString()).isEqualTo(boardColumns.get(position).get("id").asString());
            assertThat(transition.get("targetId").asString()).isEqualTo(boardColumns.get(position + 1).get("id").asString());
            assertThat(transition.get("kind").asString()).isEqualTo("FORWARD");
        }
        jdbc.update("UPDATE workflow_columns SET name = 'Changed' WHERE id = ?",
                UUID.fromString(boardColumns.get(1).get("id").asString()));
        mvc.perform(get("/api/projects/{id}/board", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflow.columns[1].name").value("Changed"));
    }

    @Test
    void givesDifferentProjectsIndependentGraphs() throws Exception {
        var first = createProject("First");
        var second = createProject("Second");
        var firstBoard = json.readTree(mvc.perform(get("/api/projects/{id}/board", first))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var secondBoard = json.readTree(mvc.perform(get("/api/projects/{id}/board", second))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var ids = new java.util.HashSet<String>();
        for (var board : new tools.jackson.databind.JsonNode[]{firstBoard, secondBoard}) {
            assertThat(ids.add(board.get("workflow").get("id").asString())).isTrue();
            for (var column : board.get("workflow").get("columns")) {
                assertThat(ids.add(column.get("id").asString())).isTrue();
            }
            for (var transition : board.get("workflow").get("transitions")) {
                assertThat(ids.add(transition.get("id").asString())).isTrue();
            }
        }
    }

    @Test
    void returnsSameNotFoundForMissingAndAnotherUsersProject() throws Exception {
        var hidden = createProject("Private");
        var otherUser = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Other user')", otherUser);
        jdbc.update("UPDATE project_members SET user_id = ? WHERE project_id = ?", otherUser, hidden);
        String missingBody = mvc.perform(get("/api/projects/{id}/board", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROJECT_NOT_FOUND"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/projects/{id}/board", hidden))
                .andExpect(status().isNotFound())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().json(missingBody));
    }

    @Test
    void rejectsMalformedAndShortenedUuid() throws Exception {
        for (var id : new String[]{"not-a-uuid", "1-1-1-1-1"}) {
            mvc.perform(get("/api/projects/{id}/board", id))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.fieldErrors").isEmpty());
        }
    }

    static Stream<Arguments> invalidFieldValues() {
        return Stream.of(
                Arguments.of(request(null, null), "name", "REQUIRED"),
                Arguments.of(request("", null), "name", "REQUIRED"),
                Arguments.of(request(" \t\r\n ", null), "name", "REQUIRED"),
                Arguments.of(request("a".repeat(121), null), "name", "TOO_LONG"),
                Arguments.of(request("😀".repeat(121), null), "name", "TOO_LONG"),
                Arguments.of(request("Name", "a".repeat(2001)), "description", "TOO_LONG"),
                Arguments.of(request("Name", "😀".repeat(2001)), "description", "TOO_LONG"),
                Arguments.of("{}", "name", "REQUIRED"));
    }

    @ParameterizedTest
    @MethodSource("invalidFieldValues")
    void returnsFieldErrorsWithoutSaving(String request, String field, String code) throws Exception {
        mvc.perform(post("/api/projects").contentType("application/json").content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field))
                .andExpect(jsonPath("$.fieldErrors[0].code").value(code));
        assertThat(projects.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "null", "[]", "{broken", "{} {}",
            "{\"name\":true}",
            "{\"name\":1.5}",
            "{\"name\":[]}",
            "{\"name\":\"Name\",\"description\":17}",
            "{\"name\":\"Name\",\"boardType\":5}",
            "{\"name\":\"Name\",\"extra\":null}"
    })
    void rejectsMalformedJsonAndWrongFieldTypes(String request) throws Exception {
        mvc.perform(post("/api/projects").contentType("application/json").content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
        assertThat(projects.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/xml", "application/octet-stream"})
    void rejectsNonJsonContentType(String contentType) throws Exception {
        mvc.perform(post("/api/projects").contentType(contentType)
                        .content(request("Name", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
        assertThat(projects.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"Name\"}",
            "{\"name\":\"Name\",\"description\":null}",
            "{\"name\":\"Name\",\"description\":\"   \"}"
    })
    void normalizesAbsentNullAndBlankDescription(String request) throws Exception {
        var response = mvc.perform(post("/api/projects").contentType("application/json").content(request))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var body = json.readTree(response.getContentAsString());
        assertThat(body.has("description")).isTrue();
        assertThat(body.get("description").isNull()).isTrue();
        assertThat(jdbc.queryForObject("SELECT description FROM projects WHERE id = ?", String.class,
                UUID.fromString(body.get("id").asString()))).isNull();
    }

    @Test
    void acceptsUnicodeLimitsAndKeepsSameSummaryAcrossRoutes() throws Exception {
        var name = "😀".repeat(120);
        var description = "😀".repeat(2000);
        var response = mvc.perform(post("/api/projects").contentType("application/json")
                        .content(request(" " + name + " ", " " + description + " ")))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var created = json.readTree(response.getContentAsString());
        assertThat(created.get("name").asString()).isEqualTo(name);
        assertThat(created.get("description").asString()).isEqualTo(description);
        assertThat(created.size()).isEqualTo(5);
        var list = json.readTree(mvc.perform(get("/api/projects")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var board = json.readTree(mvc.perform(get(response.getHeader("Location"))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(list.get("items").get(0)).isEqualTo(created);
        assertThat(board.get("project")).isEqualTo(created);
    }

    @Test
    void updatesOnlyProvidedSettingsAndInvalidatesTheBoardOncePerChange() throws Exception {
        var path = "/api/projects/" + createProject("Project");
        var board = path + "/board";
        var first = mvc.perform(get(board)).andExpect(status().isOk()).andReturn().getResponse();
        var original = json.readTree(first.getContentAsString()).get("project");
        mvc.perform(patch(path).contentType("application/json").content("{\"description\":\" Details \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Project"))
                .andExpect(jsonPath("$.description").value("Details"));
        var updated = mvc.perform(patch(path).contentType("application/json").content("{\"name\":\" New \"}"))
                .andExpect(status().isOk()).andReturn().getResponse();
        var summary = json.readTree(updated.getContentAsString());
        assertThat(summary.get("name").asString()).isEqualTo("New");
        assertThat(summary.get("description").asString()).isEqualTo("Details");
        assertThat(summary.get("id")).isEqualTo(original.get("id"));
        assertThat(summary.get("createdAt")).isEqualTo(original.get("createdAt"));
        assertThat(summary.get("currentUserRole")).isEqualTo(original.get("currentUserRole"));
        var refreshed = mvc.perform(get(board).header("If-None-Match", first.getHeader("ETag")))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertThat(json.readTree(refreshed.getContentAsString()).get("project")).isEqualTo(summary);
        assertThat(refreshed.getHeader("X-Board-Version")).isEqualTo("2");
        mvc.perform(get("/api/projects")).andExpect(jsonPath("$.items[0].name").value("New"));
        mvc.perform(patch(path).contentType("application/json").content(request(" New ", "Details")))
                .andExpect(status().isOk());
        mvc.perform(get(board).header("If-None-Match", refreshed.getHeader("ETag")))
                .andExpect(status().isNotModified());
        mvc.perform(delete(path).contentType("application/json").content("{\"confirmationName\":\"Project\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CONFIRMATION"));
        mvc.perform(delete(path).contentType("application/json").content("{\"confirmationName\":\"New\"}"))
                .andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"   \""})
    void clearsDescriptionWithoutRenamingTheProject(String value) throws Exception {
        var id = createProject("Project");
        var path = "/api/projects/" + id;
        mvc.perform(patch(path).contentType("application/json").content(request("Updated", "Details")))
                .andExpect(status().isOk());
        mvc.perform(patch(path).contentType("application/json").content("{\"description\":" + value + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated"));
        var saved = projects.findById(id).orElseThrow();
        assertThat(saved.description()).isNull();
        assertThat(saved.boardVersion()).isEqualTo(2);
    }

    @Test
    void rejectsInvalidSettingsWithoutChangingTheProjectOrRevision() throws Exception {
        var id = createProject("Original");
        var path = "/api/projects/" + id;
        for (var body : new String[]{"{}", request(null, "New"), request("  ", "New"),
                request("😀".repeat(121), null), request("New", "😀".repeat(2001))}) {
            mvc.perform(patch(path).contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        for (var body : new String[]{"[]", "{\"name\":42}", "{\"description\":false}", "{\"ownerId\":null}"}) {
            mvc.perform(patch(path).contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        var saved = projects.findById(id).orElseThrow();
        assertThat(saved.name()).isEqualTo("Original");
        assertThat(saved.description()).isNull();
        assertThat(saved.boardVersion()).isZero();
    }

    @Test
    void restoresProjectAndHistoryWhenCleanupFails() throws Exception {
        var id = createProject("Keep");
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("Cleanup failed");
        }).when(deletion).deleteContents(id);
        mvc.perform(delete("/api/projects/" + id).contentType("application/json")
                        .content("{\"confirmationName\":\"Keep\"}"))
                .andExpect(status().isInternalServerError());
        mvc.perform(get("/api/projects/" + id + "/board")).andExpect(status().isOk())
                .andExpect(jsonPath("$.workflow.columns.length()").value(3));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activity_events WHERE project_id = ?", Long.class, id)).isOne();
    }

    private static String request(Object name, Object description) {
        var fields = new java.util.LinkedHashMap<String, Object>();
        fields.put("name", name);
        fields.put("description", description);
        return JsonMapper.builder().build().writeValueAsString(fields);
    }

    private UUID createProject(String name) throws Exception {
        var response = mvc.perform(post("/api/projects").contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return UUID.fromString(json.readTree(response.getContentAsString()).get("id").asString());
    }
}
