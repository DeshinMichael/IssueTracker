package ru.nsu.issuetracker.project.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface WorkflowPermissions extends PermissionScopes {
    record TransitionRestriction(UUID roleId, UUID transitionId, List<UUID> userIds) { }

    List<TransitionRestriction> transitionRestrictions(UUID projectId);

    void setAllowedRoles(PermissionScope transition, Set<UUID> roles);

    void removeCreationRules(UUID projectId, UUID previousStart);
}
