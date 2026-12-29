package ru.nsu.issuetracker.project.dto;

import java.time.Instant;
import java.util.UUID;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.entity.Project;

public record ProjectSummary(UUID id, String name, String description,
        Instant createdAt, UserRole currentUserRole) {
    public static ProjectSummary from(Project project, UserRole role) {
        return new ProjectSummary(project.id(), project.name(), project.description(),
                project.createdAt(), role);
    }

    public static ProjectSummary from(ProjectContext context) {
        return from(context, context.projectName(), context.description());
    }

    public static ProjectSummary from(ProjectContext context, String name, String description) {
        return new ProjectSummary(context.projectId(), name, description,
                context.createdAt(), new UserRole(context.roleId(), context.roleName(), context.hasAllPermissions()));
    }

    public record UserRole(UUID id, String name, boolean hasAllPermissions) { }
}
