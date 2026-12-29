package ru.nsu.issuetracker.project.api;

import java.util.UUID;

public interface ProjectMembershipInitializer {
    void addCreator(UUID projectId, UUID userId);
}
