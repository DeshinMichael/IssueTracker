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
            case "COMMENT_NOT_FOUND" -> "Комментарий не найден";
            case "COLUMN_NOT_FOUND" -> "Колонка не найдена";
            case "ASSIGNEE_NOT_IN_PROJECT" -> "Исполнитель не участвует в проекте";
            case "CONFLICT_STATE" -> "Задача уже изменена, обновите доску";
            default -> "Некорректный запрос";
        });
        this.status = status;
        this.code = code;
        this.errors = List.copyOf(errors);
    }

    public static TaskException invalidField(String field, String code) {
        return new TaskException(400, "VALIDATION_ERROR", List.of(new ApiError.FieldError(field, code, "Проверьте поле")));
    }

    public int status() { return status; }
    public ApiError error() { return new ApiError(code, getMessage(), errors); }
}
