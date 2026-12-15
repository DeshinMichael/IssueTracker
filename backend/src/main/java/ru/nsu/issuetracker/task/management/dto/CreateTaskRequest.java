package ru.nsu.issuetracker.task.management.dto;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import ru.nsu.issuetracker.web.ApiError;

public record CreateTaskRequest(String title, String description, String priority,
        List<String> assigneeIds, List<String> tags, String dueDate) {
    private static final Instant MIN_DUE_DATE = Instant.parse("0001-01-01T00:00:00Z");
    private static final Instant MAX_DUE_DATE_EXCLUSIVE = Instant.parse("+10000-01-01T00:00:00Z");

    public Input normalized() {
        var errors = new ArrayList<ApiError.FieldError>();
        var cleanTitle = text(title, "title", 200, true, errors);
        var cleanDescription = text(description, "description", 5000, false, errors);
        var cleanPriority = priority == null ? "NORMAL" : priority;
        if (!Set.of("LOW", "NORMAL", "HIGH", "CRITICAL").contains(cleanPriority)) {
            errors.add(error("priority", "UNSUPPORTED_VALUE"));
        }
        var users = new ArrayList<UUID>();
        var seenUsers = new HashSet<UUID>();
        for (var value : assigneeIds == null ? List.<String>of() : assigneeIds) {
            if (value == null) {
                errors.add(error("assigneeIds", "REQUIRED"));
            } else {
                var id = TaskRequestIds.parse(value);
                if (!seenUsers.add(id)) {
                    errors.add(error("assigneeIds", "DUPLICATE"));
                }
                users.add(id);
            }
        }
        var cleanTags = new ArrayList<String>();
        var seenTags = new HashSet<String>();
        if (tags != null && tags.size() > 10) {
            errors.add(error("tags", "TOO_LONG"));
        }
        for (var value : tags == null ? List.<String>of() : tags) {
            var tag = text(value, "tags", 30, true, errors);
            if (tag != null) {
                if (!seenTags.add(tag)) {
                    errors.add(error("tags", "DUPLICATE"));
                }
                cleanTags.add(tag);
            }
        }
        Instant deadline = null;
        if (dueDate != null) {
            try {
                if (!dueDate.endsWith("Z")) {
                    throw new DateTimeParseException("UTC required", dueDate, 0);
                }
                deadline = Instant.parse(dueDate).truncatedTo(ChronoUnit.MICROS);
                if (deadline.isBefore(MIN_DUE_DATE) || !deadline.isBefore(MAX_DUE_DATE_EXCLUSIVE)) {
                    errors.add(error("dueDate", "INVALID_FORMAT"));
                }
            } catch (DateTimeParseException error) {
                errors.add(error("dueDate", "INVALID_FORMAT"));
            }
        }
        if (!errors.isEmpty()) {
            throw new TaskException(400, "VALIDATION_ERROR", errors);
        }
        return new Input(cleanTitle, cleanDescription, cleanPriority, List.copyOf(users), List.copyOf(cleanTags), deadline);
    }

    private static String text(String value, String field, int max, boolean required, List<ApiError.FieldError> errors) {
        var clean = value == null ? null : value.trim();
        if (clean == null || clean.isBlank()) {
            if (required) {
                errors.add(error(field, "REQUIRED"));
            }
            return null;
        }
        if (clean.codePointCount(0, clean.length()) > max) {
            errors.add(error(field, "TOO_LONG"));
        }
        if (clean.indexOf('\0') >= 0) {
            errors.add(error(field, "INVALID_FORMAT"));
        }
        return clean;
    }

    private static ApiError.FieldError error(String field, String code) {
        return new ApiError.FieldError(field, code, "Проверьте поле");
    }

    public record Input(String title, String description, String priority, List<UUID> assigneeIds,
            List<String> tags, Instant dueDate) { }
}
