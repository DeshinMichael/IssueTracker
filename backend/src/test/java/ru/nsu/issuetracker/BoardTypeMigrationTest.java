package ru.nsu.issuetracker;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

class BoardTypeMigrationTest extends PostgresTestSupport {
    @Test
    void removesBoardTypeWithoutLosingProjectTasksOrHistory() {
        var schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        var config = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema);
        config.target("4").load().migrate();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl() + "&currentSchema=" + schema, POSTGRES.getUsername(), POSTGRES.getPassword()));
        var user = UUID.randomUUID();
        var project = UUID.randomUUID();
        var workflow = UUID.randomUUID();
        var column = UUID.randomUUID();
        var task = UUID.randomUUID();
        var event = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Member')", user);
        jdbc.update("INSERT INTO projects (id, name, board_type) VALUES (?, 'Existing', 'BASIC')", project);
        jdbc.update("""
                WITH created AS (
                    INSERT INTO workflows VALUES (?, ?, ?) RETURNING id, start_column_id
                )
                INSERT INTO workflow_columns SELECT start_column_id, id, 'Start', 0 FROM created
                """, workflow, project, column);
        jdbc.update("""
                INSERT INTO tasks (id, project_id, workflow_id, column_id, creator_id, title, priority, position,
                                   created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'Existing task', 'NORMAL', 0, now(), now())
                """, task, project, workflow, column, user);
        jdbc.update("""
                INSERT INTO activity_events
                VALUES (?, ?, ?, 'Member', 'TASK_CREATED', ?, 'Existing task', ?, now(), '[]')
                """, event, project, user, task, task);

        config.target("5").load().migrate();
        jdbc.update("INSERT INTO task_tags (task_id, name, position) VALUES (?, 'legacy', 0)", task);
        jdbc.update("UPDATE tasks SET position = 3 WHERE id = ?", task);
        config.target("latest").load().migrate();

        assertThat(jdbc.queryForObject("""
                SELECT p.color FROM project_tags p JOIN task_tags tag ON p.name = tag.name
                WHERE p.project_id = ? AND tag.task_id = ? AND p.name = 'legacy'
                """, String.class, project, task)).matches("#[0-9A-F]{6}");
        assertThat(jdbc.queryForObject("SELECT position FROM tasks WHERE id = ?", Integer.class, task)).isZero();

        assertThat(jdbc.queryForMap("SELECT * FROM projects WHERE id = ?", project))
                .containsEntry("name", "Existing").doesNotContainKey("board_type");
        assertThat(jdbc.queryForObject("""
                SELECT t.title FROM tasks t JOIN activity_events e ON e.task_id = t.id AND e.project_id = t.project_id
                WHERE t.project_id = ? AND t.column_id = ? AND t.id = ? AND e.id = ?
                """, String.class, project, column, task, event)).isEqualTo("Existing task");
    }
}
