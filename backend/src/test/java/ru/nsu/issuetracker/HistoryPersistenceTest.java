package ru.nsu.issuetracker;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.model.ActivityEvent;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.history.recording.repository.HistoryRepository;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "issuetracker.local.enabled=false"})
@Transactional
class HistoryPersistenceTest extends PostgresTestSupport {
    @Autowired HistoryRepository events;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;

    @Test
    void storesImmutableSnapshotWithIndependentObjectReferences() {
        var id = UUID.randomUUID();
        var project = UUID.randomUUID();
        var actor = UUID.randomUUID();
        var task = UUID.randomUUID();
        var value = json.createObjectNode().put("name", "Original");
        var previous = json.createObjectNode().set("column", json.createObjectNode().put("name", "Previous"));
        var change = new FieldChange("column", previous, value);
        value.put("name", "Changed before append");
        ((ObjectNode) previous.get("column")).put("name", "Changed source");
        ((ObjectNode) change.beforeValue().get("column")).put("name", "Changed through accessor");
        ((ObjectNode) change.afterValue()).put("name", "Changed through accessor");
        var time = Instant.now().truncatedTo(ChronoUnit.MICROS);
        events.append(new ActivityEvent(id, project, actor, "Author", EventType.TASK_MOVED,
                task, "Task", task, time, List.of(change)));
        value.put("name", "Changed after append");
        var saved = jdbc.queryForMap("SELECT * FROM activity_events WHERE id = ?", id);
        assertThat(saved.get("project_id")).isEqualTo(project);
        assertThat(saved.get("actor_id")).isEqualTo(actor);
        assertThat(saved.get("task_id")).isEqualTo(task);
        var changes = json.readTree(saved.get("changes").toString());
        assertThat(changes.get(0).get("beforeValue").get("column").get("name").asString()).isEqualTo("Previous");
        assertThat(changes.get(0).get("afterValue").get("name").asString()).isEqualTo("Original");
        assertThat(jdbc.queryForObject("SELECT occurred_at FROM activity_events WHERE id = ?",
                java.sql.Timestamp.class, id).toInstant()).isEqualTo(time);
    }
}
