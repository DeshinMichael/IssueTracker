package ru.nsu.issuetracker.workflow.api;

import java.util.List;
import ru.nsu.issuetracker.project.exception.ProjectOperationException;

public class WorkflowException extends ProjectOperationException {
    public WorkflowException(int status, String code, String message) {
        super(status, code, message);
    }

    private WorkflowException(Violation violation) {
        super(400, "VALIDATION_ERROR", "Проверьте данные", List.of(violation));
    }

    public static WorkflowException invalid(String field, String code) {
        return new WorkflowException(new Violation(field, code, "Проверьте значение поля"));
    }

    public static WorkflowException badRequest() {
        return new WorkflowException(400, "INVALID_REQUEST", "Некорректный запрос");
    }

    public static WorkflowException invalidReturn() {
        return new WorkflowException(422, "INVALID_RETURN", "Нет прямого пути для возврата");
    }
}
