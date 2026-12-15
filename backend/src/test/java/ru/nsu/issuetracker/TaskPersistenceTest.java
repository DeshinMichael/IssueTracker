package ru.nsu.issuetracker;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.task.management.entity.Task;
import ru.nsu.issuetracker.task.management.repository.TaskRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
@Transactional
class TaskPersistenceTest extends PostgresTestSupport {
    @Autowired JdbcTemplate jdbc;
    @Autowired TaskRepository tasks;

    @Test
    void persistsTaskFieldsAssigneesAndTags() {
        var graph = graph();
        var task = tasks.saveAndFlush(task(graph, graph.column(), List.of(graph.user())));
        assertThat(jdbc.queryForObject("SELECT title FROM tasks WHERE id = ?", String.class, task.id())).isEqualTo("Task");
        assertThat(jdbc.queryForList("SELECT user_id FROM task_assignees WHERE task_id = ? ORDER BY position",
                UUID.class, task.id())).containsExactly(graph.user());
        assertThat(jdbc.queryForList("SELECT name FROM task_tags WHERE task_id = ? ORDER BY position",
                String.class, task.id())).containsExactly("backend", "database");
    }

    @Test
    void databaseRejectsColumnFromAnotherProject() {
        var first = graph();
        var second = graph();
        assertThatThrownBy(() -> tasks.saveAndFlush(task(first, second.column(), List.of())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsAssigneeOutsideProject() {
        var first = graph();
        var second = graph();
        assertThatThrownBy(() -> tasks.saveAndFlush(task(first, first.column(), List.of(second.user()))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsDuplicatePositionInColumn() {
        var graph = graph();
        tasks.saveAndFlush(task(graph, graph.column(), List.of()));
        assertThatThrownBy(() -> tasks.saveAndFlush(task(graph, graph.column(), List.of())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Task task(Graph graph, UUID column, List<UUID> assignees) {
        return new Task(UUID.randomUUID(), graph.project(), graph.workflow(), column, graph.user(),
                "Task", null, "NORMAL", null, 0, Instant.now(), assignees, List.of("backend", "database"));
    }

    private Graph graph() {
        var graph = new Graph(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        var role = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, display_name) VALUES (?, 'Member')", graph.user());
        jdbc.update("INSERT INTO projects (id, name, board_type) VALUES (?, 'Tasks', 'BASIC')", graph.project());
        jdbc.update("INSERT INTO workflows VALUES (?, ?, ?)", graph.workflow(), graph.project(), graph.column());
        jdbc.update("INSERT INTO workflow_columns VALUES (?, ?, 'Start', 0)", graph.column(), graph.workflow());
        jdbc.update("INSERT INTO roles VALUES (?, ?, 'Creator', true)", role, graph.project());
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", graph.project(), graph.user(), role);
        return graph;
    }

    private record Graph(UUID project, UUID workflow, UUID column, UUID user) { }
}
