package ru.nsu.issuetracker.project.permission.entity;

import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ScopeKind;

public record PermissionMatrix(List<PermissionRule> rules) {
    public PermissionMatrix {
        rules = List.copyOf(rules);
    }

    public boolean includes(ProjectAction action, PermissionScope scope) {
        return rules.stream().anyMatch(rule -> rule.action() == action && covers(rule, scope));
    }

    public boolean allows(ProjectAction action, PermissionScope scope, UUID actor) {
        return rules.stream().anyMatch(rule -> rule.action() == action && covers(rule, scope)
                && (rule.userRestrictions().isEmpty() || rule.userRestrictions().contains(actor)));
    }

    public boolean canGrant(PermissionRule grant, PermissionScope scope, UUID actor) {
        return rules.stream().anyMatch(rule -> rule.action() == grant.action() && covers(rule, scope)
                && !(rule.scopeType() == ScopeKind.COLUMN && grant.scopeType() == ScopeKind.TASK)
                && (rule.userRestrictions().isEmpty() || (rule.userRestrictions().contains(actor)
                && !grant.userRestrictions().isEmpty() && rule.userRestrictions().containsAll(grant.userRestrictions()))));
    }

    private boolean covers(PermissionRule rule, PermissionScope scope) {
        return switch (rule.scopeType()) {
            case PROJECT -> rule.scopeId().equals(scope.projectId());
            case COLUMN -> rule.scopeId().equals(scope.columnId());
            case TASK, TRANSITION -> rule.scopeType() == scope.kind() && rule.scopeId().equals(scope.resourceId());
        };
    }
}
