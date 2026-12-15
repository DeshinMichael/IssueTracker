package ru.nsu.issuetracker.history.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ActivityEvent(UUID id, UUID projectId, UUID actorId, String actorName, EventType eventType,
        UUID objectId, String objectName, UUID taskId, Instant occurredAt, List<FieldChange> changes) {
    public ActivityEvent {
        changes = List.copyOf(changes);
    }
}
