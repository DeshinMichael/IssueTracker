package ru.nsu.issuetracker.history.recording.repository;

import java.time.ZoneOffset;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.nsu.issuetracker.history.model.ActivityEvent;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class HistoryRepository {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public HistoryRepository(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void append(ActivityEvent event) {
        jdbc.update("""
                INSERT INTO activity_events
                    (id, project_id, actor_id, actor_name, event_type, object_id, object_name, task_id, occurred_at, changes)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                """, event.id(), event.projectId(), event.actorId(), event.actorName(), event.eventType().name(),
                event.objectId(), event.objectName(), event.taskId(), event.occurredAt().atOffset(ZoneOffset.UTC),
                json.writeValueAsString(event.changes()));
    }
}
