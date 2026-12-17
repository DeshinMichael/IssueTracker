package ru.nsu.issuetracker.project.api;

import java.util.Set;
import java.util.UUID;

public interface WorkflowPermissions {
    void setAllowedRoles(PermissionScope transition, Set<UUID> roles);

    void removeScope(PermissionScope scope);

    void removeCreationRules(UUID projectId, UUID previousStart);
}
