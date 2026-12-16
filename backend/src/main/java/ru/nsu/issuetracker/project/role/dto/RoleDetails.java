package ru.nsu.issuetracker.project.role.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public record RoleDetails(UUID id, String name, String description, boolean isSystem, boolean hasAllPermissions,
        Map<String, RuleGroup> permissions) {
    public record RuleGroup(List<?> rules) { }

    private static final RuleGroup EMPTY = new RuleGroup(List.of());
    static final Map<String, RuleGroup> EMPTY_PERMISSIONS = Map.of("projectAndMembers", EMPTY,
            "workflow", EMPTY, "commentsAndHistory", EMPTY, "tasks", EMPTY, "projectAccess", EMPTY);

    public static RoleDetails from(ProjectRole role) {
        return new RoleDetails(role.id(), role.name(), role.description(), role.isSystem(), role.hasAllPermissions(),
                EMPTY_PERMISSIONS);
    }
}
