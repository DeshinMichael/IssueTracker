package ru.nsu.issuetracker.task.board.dto;

import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.task.management.dto.TaskCard;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;

public record ProjectBoard(ProjectSummary project, WorkflowDetails workflow, List<TaskCard> tasks) {
    public record WorkflowDetails(UUID id, UUID startColumnId, List<ColumnDetails> columns,
            List<TransitionDetails> transitions) { }

    public record ColumnDetails(UUID id, String name, int position) { }

    public record TransitionDetails(UUID id, UUID sourceId, UUID targetId, String kind) { }
}
