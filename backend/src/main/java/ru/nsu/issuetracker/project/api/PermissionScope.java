package ru.nsu.issuetracker.project.api;

import java.util.UUID;

public record PermissionScope(UUID projectId, ScopeKind kind, UUID resourceId, UUID columnId) {
    public static PermissionScope project(UUID projectId) {
        return new PermissionScope(projectId, ScopeKind.PROJECT, projectId, null);
    }

    public static PermissionScope task(UUID projectId, UUID taskId) {
        return new PermissionScope(projectId, ScopeKind.TASK, taskId, null);
    }

    public static PermissionScope column(UUID projectId, UUID columnId) {
        return new PermissionScope(projectId, ScopeKind.COLUMN, columnId, columnId);
    }

    public static PermissionScope transition(UUID projectId, UUID transitionId, UUID sourceId) {
        return new PermissionScope(projectId, ScopeKind.TRANSITION, transitionId, sourceId);
    }
}
