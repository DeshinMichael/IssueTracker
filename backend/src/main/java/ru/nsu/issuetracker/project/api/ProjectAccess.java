package ru.nsu.issuetracker.project.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ProjectAccess {
    Map<UUID, List<UUID>> allowedRoles(UUID projectId, List<PermissionScope> transitions);

    ProjectContext require(UUID projectId, ProjectAction action, PermissionScope scope);

    ProjectContext lockForChange(UUID projectId, ProjectAction action, PermissionScope scope);
}
