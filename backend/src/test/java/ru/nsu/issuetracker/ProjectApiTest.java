package ru.nsu.issuetracker;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import ru.nsu.issuetracker.project.ProjectMember;
import ru.nsu.issuetracker.project.ProjectMemberRepository;
import ru.nsu.issuetracker.project.ProjectRepository;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
                                {"name":"  Учебный проект  ","description":"  Описание  ","boardType":"BASIC"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Учебный проект"))
                .andExpect(jsonPath("$.description").value("Описание"))
                .andExpect(jsonPath("$.boardType").value("BASIC"))
                .andExpect(jsonPath("$.currentUserRole.name").value("Создатель"))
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
                        .content(json.writeValueAsString(Map.of("name", "Rollback", "boardType", "BASIC"))))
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
                "{\"name\":\"Test\",\"boardType\":\"BASIC\",\"ownerId\":\"ignored\"}",
                "{\"name\":42,\"boardType\":\"BASIC\"}"}) {
            mvc.perform(post("/api/projects").contentType("application/json").content(request))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.fieldErrors").isEmpty());
        }
        assertThat(projects.count()).isZero();
    }
}
