package ru.nsu.issuetracker.project.api;

import java.util.UUID;

public record PermissionScope(UUID projectId, ScopeKind kind, UUID resourceId) {
    public static PermissionScope project(UUID projectId) {
        return new PermissionScope(projectId, ScopeKind.PROJECT, projectId);
    }

    public static PermissionScope task(UUID projectId, UUID taskId) {
        return new PermissionScope(projectId, ScopeKind.TASK, taskId);
    }
}
