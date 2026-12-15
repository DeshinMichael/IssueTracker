package ru.nsu.issuetracker.project.api;

import java.util.UUID;

public interface InitialWorkflow {
    void createForProject(UUID projectId);
}
