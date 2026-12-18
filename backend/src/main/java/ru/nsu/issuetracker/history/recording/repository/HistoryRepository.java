package ru.nsu.issuetracker.history.recording.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.nsu.issuetracker.history.api.HistoryFilter;
import ru.nsu.issuetracker.history.model.ActivityEvent;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.history.model.HistoryPage;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class HistoryRepository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate queries;
    private final JsonMapper json;

    public HistoryRepository(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.queries = new NamedParameterJdbcTemplate(jdbc);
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

    public HistoryPage find(UUID projectId, UUID taskId, UUID actorId, HistoryFilter filter) {
        var params = new MapSqlParameterSource("project", projectId);
        String scope = " FROM activity_events WHERE project_id = :project";
        if (taskId != null) {
            scope += " AND task_id = :task";
            params.addValue("task", taskId);
        }
        if (actorId != null) {
            scope += " AND actor_id = :actor";
            params.addValue("actor", actorId);
        }
        if (!filter.types().isEmpty()) {
            scope += " AND event_type IN (:types)";
            params.addValue("types", filter.types().stream().map(Enum::name).toList());
        }
        if (filter.from() != null) {
            var start = filter.from().truncatedTo(ChronoUnit.MICROS);
            scope += start.equals(filter.from()) ? " AND occurred_at >= :start" : " AND occurred_at > :start";
            params.addValue("start", start.atOffset(ZoneOffset.UTC));
        }
        if (filter.to() != null) {
            scope += " AND occurred_at <= :end";
            params.addValue("end", filter.to().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC));
        }
        long total = queries.queryForObject("SELECT count(*)" + scope, params, Long.class);
        params.addValue("limit", filter.limit()).addValue("offset", filter.offset());
        var items = queries.query("SELECT *" + scope + " ORDER BY occurred_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, this::read);
        return new HistoryPage(items, total);
    }

    private ActivityEvent read(ResultSet row, int index) throws SQLException {
        return new ActivityEvent(row.getObject("id", UUID.class), row.getObject("project_id", UUID.class),
                row.getObject("actor_id", UUID.class), row.getString("actor_name"),
                EventType.valueOf(row.getString("event_type")), row.getObject("object_id", UUID.class),
                row.getString("object_name"), row.getObject("task_id", UUID.class),
                row.getTimestamp("occurred_at").toInstant(), List.of(json.readValue(row.getString("changes"), FieldChange[].class)));
    }
}
