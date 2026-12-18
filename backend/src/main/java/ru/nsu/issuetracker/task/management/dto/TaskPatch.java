package ru.nsu.issuetracker.task.management.dto;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import tools.jackson.databind.JsonNode;

public record TaskPatch(JsonNode fields) {
    private static final Set<String> EDIT_FIELDS = Set.of("title", "description", "priority", "assigneeIds", "dueDate");

    public TaskPatch {
        if (!fields.isObject() || fields.propertyNames().stream().noneMatch(EDIT_FIELDS::contains)
                || fields.propertyNames().stream().anyMatch(key -> !EDIT_FIELDS.contains(key) && !key.equals("expectedUpdatedAt"))) {
            throw new TaskException(400, "VALIDATION_ERROR");
        }
    }

    public void checkVersion(Instant current) {
        if (!fields.has("expectedUpdatedAt")) {
            return;
        }
        try {
            if (!current.equals(Instant.parse(text("expectedUpdatedAt", null, false)))) {
                throw new TaskException(409, "CONFLICT_STATE");
            }
        } catch (DateTimeParseException error) {
            throw new TaskException(400, "VALIDATION_ERROR");
        }
    }

    public CreateTaskRequest.Input normalized(TaskDetails current) {
        var assignees = current.assignees().stream().map(person -> person.id().toString()).toList();
        return new CreateTaskRequest(text("title", current.title(), false),
                text("description", current.description(), true), text("priority", current.priority(), false),
                list("assigneeIds", assignees), current.tags(),
                text("dueDate", current.dueDate() == null ? null : current.dueDate().toString(), true)).normalized();
    }

    private String text(String key, String fallback, boolean nullable) {
        var value = fields.get(key);
        if (value == null) {
            return fallback;
        }
        if (nullable && value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw new TaskException(400, "VALIDATION_ERROR");
        }
        return value.asString();
    }

    private List<String> list(String key, List<String> fallback) {
        var value = fields.get(key);
        if (value == null) {
            return fallback;
        }
        if (value.isNull()) {
            return List.of();
        }
        if (!value.isArray()) {
            throw new TaskException(400, "VALIDATION_ERROR");
        }
        var result = new ArrayList<String>();
        for (var item : value) {
            if (!item.isString()) {
                throw new TaskException(400, "VALIDATION_ERROR");
            }
            result.add(item.asString());
        }
        return result;
    }
}
