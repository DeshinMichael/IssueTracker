package ru.nsu.issuetracker.project.permission.dto;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.project.management.exception.ProjectRoleException;
import ru.nsu.issuetracker.project.permission.entity.PermissionRule;
import tools.jackson.databind.JsonNode;

public class PermissionInput {
    public static final Map<String, ProjectAction> MANAGERS = Map.of(
            "projectAndMembers", ProjectAction.MANAGE_PROJECT_PERMISSIONS,
            "workflow", ProjectAction.MANAGE_COLUMN_PERMISSIONS,
            "commentsAndHistory", ProjectAction.MANAGE_COMMENT_PERMISSIONS,
            "tasks", ProjectAction.MANAGE_TASK_PERMISSIONS,
            "projectAccess", ProjectAction.MANAGE_PROJECT_PERMISSIONS);

    private record Key(ProjectAction action, ScopeKind kind, UUID id) { }

    public static List<PermissionRule> merge(List<PermissionRule> existing, JsonNode input) {
        if (input == null) {
            return existing;
        }
        if (!input.isObject() || !MANAGERS.keySet().containsAll(input.propertyNames())) {
            throw invalid();
        }
        var result = new ArrayList<PermissionRule>();
        existing.stream().filter(rule -> !input.has(rule.action().group())).forEach(result::add);
        var keys = new HashSet<Key>();
        for (var group : input.propertyNames()) {
            var rules = input.get(group).path("rules");
            if (!rules.isArray()) {
                throw invalid();
            }
            for (var node : rules) {
                var rule = parse(node);
                if (!group.equals(rule.action().group()) || !rule.action().supports(rule.scopeType())
                        || !keys.add(new Key(rule.action(), rule.scopeType(), rule.scopeId()))) {
                    throw invalid();
                }
                result.add(rule);
            }
        }
        return result;
    }

    private static PermissionRule parse(JsonNode node) {
        try {
            var action = ProjectAction.valueOf(node.path("action").asString(""));
            var kind = ScopeKind.valueOf(node.path("scopeType").asString(""));
            var id = UUID.fromString(node.path("scopeId").asString(""));
            var users = new ArrayList<UUID>();
            if (node.has("userRestrictions")) {
                var restrictions = node.get("userRestrictions");
                if (!restrictions.isArray()) {
                    throw invalid();
                }
                for (var user : restrictions) {
                    users.add(UUID.fromString(user.asString("")));
                }
                if (new HashSet<>(users).size() != users.size()) {
                    throw invalid();
                }
            }
            return new PermissionRule(action, kind, id, users);
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
    }

    private static ProjectRoleException invalid() {
        return new ProjectRoleException(400, "VALIDATION_ERROR", "Проверьте правила разрешений");
    }
}
