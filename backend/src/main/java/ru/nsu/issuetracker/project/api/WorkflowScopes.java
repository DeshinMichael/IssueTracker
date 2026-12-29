package ru.nsu.issuetracker.project.api;

import java.util.Optional;
import java.util.UUID;

public interface WorkflowScopes {
    boolean containsColumn(UUID projectId, UUID columnId);

    boolean isInitialColumn(UUID projectId, UUID columnId);

    Optional<UUID> transitionSource(UUID projectId, UUID transitionId);
}
