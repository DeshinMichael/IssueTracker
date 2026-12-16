package ru.nsu.issuetracker.project.role.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ru.nsu.issuetracker.project.management.exception.ProjectValidationException;
import ru.nsu.issuetracker.web.ApiError;

public record CreateRoleRequest(String name, String description, List<UUID> userIds,
        Map<String, RoleDetails.RuleGroup> permissions, Boolean isSystem, Boolean hasAllPermissions) {
    public CreateRoleRequest normalized() {
        var errors = new ArrayList<ApiError.FieldError>();
        var title = name == null ? "" : name.strip();
        var text = description == null ? null : description.strip();
        if (title.isEmpty() || title.codePointCount(0, title.length()) > 60) {
            errors.add(new ApiError.FieldError("name", "INVALID_LENGTH", "Укажите от 1 до 60 символов"));
        }
        if (text != null && text.codePointCount(0, text.length()) > 500) {
            errors.add(new ApiError.FieldError("description", "TOO_LONG", "Допускается до 500 символов"));
        }
        if (Boolean.TRUE.equals(isSystem)) {
            errors.add(new ApiError.FieldError("isSystem", "INVALID", "Нельзя создать системную роль"));
        }
        if (Boolean.TRUE.equals(hasAllPermissions)) {
            errors.add(new ApiError.FieldError("hasAllPermissions", "INVALID", "Можно создать только обычную роль"));
        }
        if (permissions != null && !RoleDetails.EMPTY_PERMISSIONS.entrySet().containsAll(permissions.entrySet())) {
            errors.add(new ApiError.FieldError("permissions", "UNSUPPORTED", "Допускаются только пустые группы прав"));
        }
        if (userIds != null && userIds.stream().anyMatch(java.util.Objects::isNull)) {
            errors.add(new ApiError.FieldError("userIds", "INVALID", "Укажите идентификаторы участников"));
        }
        if (!errors.isEmpty()) {
            throw new ProjectValidationException(errors);
        }
        return new CreateRoleRequest(title, text, userIds == null ? List.of() : userIds, permissions, false, false);
    }
}
