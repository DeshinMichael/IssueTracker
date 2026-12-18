package ru.nsu.issuetracker.task.management.dto;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import tools.jackson.databind.JsonNode;

public record TaskPatch(JsonNode fields) {
    private static final Set<String> EDIT_FIELDS = Set.of("title", "description", "priority", "assigneeIds", "dueDate", "position");

    public TaskPatch {
        if (!fields.isObject()) {
            throw new TaskException(400, "INVALID_REQUEST");
        }
        if (fields.isEmpty() || (fields.size() == 1 && fields.has("expectedUpdatedAt"))) {
            throw new TaskException(400, "VALIDATION_ERROR");
        }
        for (var key : fields.propertyNames()) {
            if (!EDIT_FIELDS.contains(key) && !key.equals("tags") && !key.equals("expectedUpdatedAt")) {
                throw new TaskException(400, "INVALID_REQUEST");
            }
        }
    }

    public boolean editsDetails() {
        return EDIT_FIELDS.stream().anyMatch(fields::has);
    }

    public boolean editsTags() {
        return fields.has("tags");
    }

    public int position(int current) {
        var value = fields.get("position");
        if (value == null) {
            return current;
        }
        if (!value.isIntegralNumber()) {
            throw new TaskException(400, "INVALID_REQUEST");
        }
        if (!value.canConvertToInt() || value.asInt() < 0) {
            throw TaskException.invalidField("position", "INVALID_FORMAT");
        }
        return value.asInt();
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
            throw TaskException.invalidField("expectedUpdatedAt", "INVALID_FORMAT");
        }
    }

    public CreateTaskRequest.Input normalized(TaskDetails current) {
        var assignees = current.assignees().stream().map(person -> person.id().toString()).toList();
        return new CreateTaskRequest(text("title", current.title(), false),
                text("description", current.description(), true), text("priority", current.priority(), false),
                list("assigneeIds", assignees), list("tags", current.tags()),
                text("dueDate", current.dueDate() == null ? null : current.dueDate().toString(), true)).normalized();
    }

    private String text(String key, String fallback, boolean nullable) {
        var value = fields.get(key);
        if (value == null) {
            return fallback;
        }
        if (value.isNull()) {
            if (!nullable) {
                throw TaskException.invalidField(key, "REQUIRED");
            }
            return null;
        }
        if (!value.isString()) {
            throw new TaskException(400, "INVALID_REQUEST");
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
            throw new TaskException(400, "INVALID_REQUEST");
        }
        var result = new ArrayList<String>();
        for (var item : value) {
            if (item.isNull()) {
                throw TaskException.invalidField(key, "REQUIRED");
            }
            if (!item.isString()) {
                throw new TaskException(400, "INVALID_REQUEST");
            }
            result.add(item.asString());
        }
        return result;
    }
}
