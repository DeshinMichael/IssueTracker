package ru.nsu.issuetracker.workflow.api;

import java.util.UUID;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;

public interface ColumnTaskRelocation {
    boolean hasTasks(UUID projectId, UUID columnId);

    void relocate(UUID projectId, WorkflowColumn source, WorkflowColumn target);
}
