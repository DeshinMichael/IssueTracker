package ru.nsu.issuetracker.project.dto;

import java.time.Instant;
import java.util.UUID;
import ru.nsu.issuetracker.project.entity.Project;
import ru.nsu.issuetracker.project.entity.ProjectRole;

public record ProjectSummary(UUID id, String name, String description, String boardType,
        Instant createdAt, UserRole currentUserRole) {
    public static ProjectSummary from(Project project, ProjectRole role) {
        return new ProjectSummary(project.id(), project.name(), project.description(), project.boardType(),
                project.createdAt(), new UserRole(role.name(), role.hasAllPermissions()));
    }

    public record UserRole(String name, boolean hasAllPermissions) { }
}
