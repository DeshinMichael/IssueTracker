package ru.nsu.issuetracker.workflow.api;

import java.util.List;
import ru.nsu.issuetracker.web.ApiError;

public class WorkflowException extends RuntimeException {
    private final int status;
    private final ApiError error;

    public WorkflowException(int status, String code, String message) {
        this(status, new ApiError(code, message, List.of()));
    }

    private WorkflowException(int status, ApiError error) {
        super(error.message());
        this.status = status;
        this.error = error;
    }

    public static WorkflowException invalid(String field, String code) {
        var detail = new ApiError.FieldError(field, code, "Проверьте значение поля");
        return new WorkflowException(400, new ApiError("VALIDATION_ERROR", "Проверьте данные", List.of(detail)));
    }

    public static WorkflowException badRequest() {
        return new WorkflowException(400, "INVALID_REQUEST", "Некорректный запрос");
    }

    public static WorkflowException invalidReturn() {
        return new WorkflowException(422, "INVALID_RETURN", "Нет прямого пути для возврата");
    }

    public int status() { return status; }
    public ApiError error() { return error; }
}
