package ru.nsu.issuetracker.task.management.dto;

import java.util.ArrayList;
import java.util.UUID;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import ru.nsu.issuetracker.web.ApiError;

public record MoveTaskRequest(String expectedColumnId, String targetColumnId) {
    public Input normalized() {
        var errors = new ArrayList<ApiError.FieldError>();
        if (expectedColumnId == null) {
            errors.add(new ApiError.FieldError("expectedColumnId", "REQUIRED", "Укажите исходную колонку"));
        }
        if (targetColumnId == null) {
            errors.add(new ApiError.FieldError("targetColumnId", "REQUIRED", "Укажите целевую колонку"));
        }
        if (!errors.isEmpty()) {
            throw new TaskException(400, "VALIDATION_ERROR", errors);
        }
        return new Input(TaskRequestIds.parse(expectedColumnId), TaskRequestIds.parse(targetColumnId));
    }

    public record Input(UUID expectedColumnId, UUID targetColumnId) { }
}
