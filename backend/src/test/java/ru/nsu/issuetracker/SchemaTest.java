package ru.nsu.issuetracker;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"spring.config.import=", "issuetracker.local.enabled=false"})
class SchemaTest extends PostgresTestSupport {
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;

    @Test
    void migrationCreatesScenarioTablesAndCanRunAgain() {
        assertThat(jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
                """, String.class)).containsExactlyInAnyOrder("users", "projects", "workflows",
                "workflow_columns", "transitions", "roles", "project_members", "tasks", "task_assignees", "task_tags", "project_tags",
                "activity_events", "permission_rules", "project_invitations", "task_comments");
        flyway.validate();
        assertThat(flyway.migrate().migrationsExecuted).isZero();
    }

    @Test
    @Transactional
    void projectGraphCanBeInsertedInOneTransaction() {
        var graph = createGraph();
        var column = UUID.randomUUID();
        jdbc.update("INSERT INTO workflow_columns VALUES (?, ?, 'Done', 1)", column, graph.workflow());
        jdbc.update("INSERT INTO transitions VALUES (?, ?, ?, ?, 'FORWARD')",
                UUID.randomUUID(), graph.workflow(), graph.start(), column);
        jdbc.execute("SET CONSTRAINTS ALL IMMEDIATE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transitions WHERE workflow_id = ?",
                Long.class, graph.workflow())).isEqualTo(1L);
    }

    @Test
    @Transactional
    void transitionCannotReferenceAnotherWorkflow() {
        var first = createGraph();
        var second = createGraph();
        assertThatThrownBy(() -> jdbc.update("INSERT INTO transitions VALUES (?, ?, ?, ?, 'FORWARD')",
                UUID.randomUUID(), first.workflow(), first.start(), second.start()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void startColumnMustBelongToWorkflow() {
        var first = createGraph();
        var second = createGraph();
        jdbc.update("UPDATE workflows SET start_column_id = ? WHERE id = ?", second.start(), first.workflow());
        assertThatThrownBy(() -> jdbc.execute("SET CONSTRAINTS ALL IMMEDIATE"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void membershipCannotUseRoleFromAnotherProject() {
        var first = createGraph();
        var second = createGraph();
        var user = createUser();
        var role = createRole(first.project());
        assertThatThrownBy(() -> jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)",
                second.project(), user, role)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void membershipCannotBeDuplicated() {
        var graph = createGraph();
        var user = createUser();
        var role = createRole(graph.project());
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", graph.project(), user, role);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)",
                graph.project(), user, role)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void failedProjectCreationRollsBackAllRows() {
        var project = UUID.randomUUID();
        var transaction = new org.springframework.transaction.support.TransactionTemplate(
                new org.springframework.jdbc.support.JdbcTransactionManager(jdbc.getDataSource()));
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO projects (id, name) VALUES (?, 'Rollback')", project);
            jdbc.update("INSERT INTO workflows VALUES (?, ?, ?)", UUID.randomUUID(), project, UUID.randomUUID());
            jdbc.execute("SET CONSTRAINTS ALL IMMEDIATE");
        })).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM projects WHERE id = ?", Long.class, project))
                .isZero();
    }

    private Graph createGraph() {
        var graph = new Graph(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        jdbc.update("INSERT INTO projects (id, name) VALUES (?, 'Test')", graph.project());
        jdbc.update("INSERT INTO workflows VALUES (?, ?, ?)", graph.workflow(), graph.project(), graph.start());
        jdbc.update("INSERT INTO workflow_columns VALUES (?, ?, 'Start', 0)", graph.start(), graph.workflow());
        return graph;
    }

    private UUID createUser() {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Test')", id);
        return id;
    }

    private UUID createRole(UUID project) {
        var id = UUID.randomUUID();
        jdbc.update("INSERT INTO roles VALUES (?, ?, 'Creator', true)", id, project);
        return id;
    }

    private record Graph(UUID project, UUID workflow, UUID start) { }
}
