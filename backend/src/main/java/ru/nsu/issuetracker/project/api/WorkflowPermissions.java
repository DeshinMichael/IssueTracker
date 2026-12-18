package ru.nsu.issuetracker.project.api;

import java.util.Set;
import java.util.UUID;

public interface WorkflowPermissions extends PermissionScopes {
    void setAllowedRoles(PermissionScope transition, Set<UUID> roles);

    void removeCreationRules(UUID projectId, UUID previousStart);
}
