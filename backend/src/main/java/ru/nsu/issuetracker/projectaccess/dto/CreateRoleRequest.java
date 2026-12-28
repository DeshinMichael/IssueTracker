package ru.nsu.issuetracker.projectaccess.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.project.exception.ProjectOperationException.Violation;
import ru.nsu.issuetracker.project.exception.ProjectValidationException;
import tools.jackson.databind.JsonNode;

public record CreateRoleRequest(String name, String description, List<UUID> userIds,
        JsonNode permissions, Boolean isSystem, Boolean hasAllPermissions) {
    public CreateRoleRequest normalized() {
        var errors = new ArrayList<Violation>();
        var title = name == null ? "" : name.strip();
        var text = description == null ? null : description.strip();
        if (title.isEmpty() || title.codePointCount(0, title.length()) > 60) {
            errors.add(new Violation("name", "INVALID_LENGTH", "Укажите от 1 до 60 символов"));
        }
        if (text != null && text.codePointCount(0, text.length()) > 500) {
            errors.add(new Violation("description", "TOO_LONG", "Допускается до 500 символов"));
        }
        if (Boolean.TRUE.equals(isSystem)) {
            errors.add(new Violation("isSystem", "INVALID", "Нельзя создать системную роль"));
        }
        if (Boolean.TRUE.equals(hasAllPermissions)) {
            errors.add(new Violation("hasAllPermissions", "INVALID", "Можно создать только обычную роль"));
        }
        if (userIds != null && userIds.stream().anyMatch(java.util.Objects::isNull)) {
            errors.add(new Violation("userIds", "INVALID", "Укажите идентификаторы участников"));
        }
        if (!errors.isEmpty()) {
            throw new ProjectValidationException(errors);
        }
        return new CreateRoleRequest(title, text, userIds == null ? List.of() : userIds, permissions, false, false);
    }
}
