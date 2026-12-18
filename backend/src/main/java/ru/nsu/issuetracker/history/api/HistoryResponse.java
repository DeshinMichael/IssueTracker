package ru.nsu.issuetracker.history.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.history.model.ActivityEvent;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.HistoryPage;
import tools.jackson.databind.JsonNode;

public record HistoryResponse(List<Item> items, long total) {
    public record Actor(UUID id, String name) { }

    public record Change(String field, JsonNode oldValue, JsonNode newValue) { }

    public record Item(UUID id, UUID projectId, UUID taskId, Actor actor, EventType eventType, UUID objectId,
            String objectName, List<Change> changes, Instant createdAt) {
        static Item from(ActivityEvent event) {
            var changes = event.changes().stream()
                    .map(change -> new Change(change.field().equals("column") ? "columnId" : change.field(),
                            change.beforeValue(), change.afterValue())).toList();
            return new Item(event.id(), event.projectId(), event.taskId(), new Actor(event.actorId(), event.actorName()),
                    event.eventType(), event.objectId(), event.objectName(), changes, event.occurredAt());
        }
    }

    public static HistoryResponse from(HistoryPage page) {
        return new HistoryResponse(page.items().stream().map(Item::from).toList(), page.total());
    }
}
