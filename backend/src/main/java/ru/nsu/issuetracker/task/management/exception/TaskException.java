package ru.nsu.issuetracker.task.management.exception;

import java.util.List;
import ru.nsu.issuetracker.web.ApiError;

public class TaskException extends RuntimeException {
    private final int status;
    private final String code;
    private final List<ApiError.FieldError> errors;

    public TaskException(int status, String code) {
        this(status, code, List.of());
    }

    public TaskException(int status, String code, List<ApiError.FieldError> errors) {
        super(switch (code) {
            case "VALIDATION_ERROR" -> "Проверьте поля формы";
            case "TASK_NOT_FOUND" -> "Задача не найдена";
            case "COLUMN_NOT_FOUND" -> "Колонка не найдена";
            case "ASSIGNEE_NOT_IN_PROJECT" -> "Исполнитель не участвует в проекте";
            case "CONFLICT_STATE" -> "Задача уже перемещена, обновите доску";
            case "TRANSITION_NOT_ALLOWED" -> "Переход между колонками запрещён";
            default -> "Некорректный запрос";
        });
        this.status = status;
        this.code = code;
        this.errors = List.copyOf(errors);
    }

    public int status() { return status; }
    public ApiError error() { return new ApiError(code, getMessage(), errors); }
}
