package ru.nsu.issuetracker.project.permission.entity;

import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ScopeKind;

public record PermissionRule(ProjectAction action, ScopeKind scopeType, UUID scopeId, List<UUID> userRestrictions) {
    public PermissionRule {
        userRestrictions = List.copyOf(userRestrictions);
    }
}
