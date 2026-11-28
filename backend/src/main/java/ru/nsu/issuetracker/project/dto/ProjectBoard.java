package ru.nsu.issuetracker.project.dto;

import java.util.List;
import java.util.UUID;

public record ProjectBoard(ProjectSummary project, WorkflowDetails workflow, List<Object> tasks) {
    public record WorkflowDetails(UUID id, UUID startColumnId, List<ColumnDetails> columns,
            List<TransitionDetails> transitions) { }

    public record ColumnDetails(UUID id, String name, int position) { }

    public record TransitionDetails(UUID id, UUID sourceId, UUID targetId, String kind) { }
}
