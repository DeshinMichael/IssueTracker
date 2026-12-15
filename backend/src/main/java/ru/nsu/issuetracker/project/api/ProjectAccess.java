package ru.nsu.issuetracker.project.api;

import java.util.UUID;

public interface ProjectAccess {
    ProjectContext require(UUID projectId, ProjectAction action, PermissionScope scope);

    ProjectContext lockForChange(UUID projectId, ProjectAction action, PermissionScope scope);
}
