package ru.nsu.issuetracker.project.role.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public record RoleDetails(UUID id, String name, String description, boolean isSystem, boolean hasAllPermissions,
        Map<String, RuleGroup> permissions) {
    public record RuleGroup(List<?> rules) { }

    public static RoleDetails from(ProjectRole role) {
        var empty = new RuleGroup(List.of());
        return new RoleDetails(role.id(), role.name(), role.description(), role.isSystem(), role.hasAllPermissions(),
                Map.of("projectAndMembers", empty, "workflow", empty, "commentsAndHistory", empty,
                        "tasks", empty, "projectAccess", empty));
    }
}
