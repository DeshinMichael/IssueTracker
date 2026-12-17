package ru.nsu.issuetracker.workflow.api;

import java.util.List;
import java.util.UUID;

public record WorkflowBoard(UUID id, UUID startColumnId, List<ColumnDetails> columns,
        List<TransitionDetails> transitions) {
    public record ColumnDetails(UUID id, String name, int position) { }

    public record TransitionDetails(UUID id, UUID sourceId, UUID targetId, String kind, List<UUID> allowedRoleIds) { }
}
