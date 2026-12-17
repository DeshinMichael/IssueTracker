package ru.nsu.issuetracker.workflow.api;

import java.util.UUID;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;

public interface ColumnTasks {
    boolean occupied(UUID projectId, UUID columnId);

    void migrate(UUID projectId, WorkflowColumn source, WorkflowColumn target);
}
