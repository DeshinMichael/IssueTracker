package ru.nsu.issuetracker.project.role.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import ru.nsu.issuetracker.project.permission.dto.PermissionInput;
import ru.nsu.issuetracker.project.permission.entity.PermissionRule;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public record RoleDetails(UUID id, String name, String description, boolean isSystem, boolean hasAllPermissions,
        Map<String, RuleGroup> permissions) {
    public record RuleGroup(List<PermissionRule> rules) { }

    public static RoleDetails from(ProjectRole role, List<PermissionRule> rules) {
        var groups = new java.util.LinkedHashMap<String, RuleGroup>();
        for (String group : PermissionInput.MANAGERS.keySet()) {
            groups.put(group, new RuleGroup(rules.stream().filter(r -> group.equals(r.action().group())).toList()));
        }
        return new RoleDetails(role.id(), role.name(), role.description(), role.isSystem(), role.hasAllPermissions(),
                groups);
    }
}
