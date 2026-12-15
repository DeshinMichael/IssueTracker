package ru.nsu.issuetracker.workflow.api;

import java.util.Optional;
import java.util.UUID;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;

public interface WorkflowQueries {
    WorkflowBoard board(UUID projectId);

    WorkflowColumn initialColumn(UUID projectId);

    Optional<WorkflowColumn> column(UUID workflowId, UUID columnId);

    WorkflowTransition requireTransition(UUID projectId, UUID workflowId, UUID sourceId, UUID targetId);
}
