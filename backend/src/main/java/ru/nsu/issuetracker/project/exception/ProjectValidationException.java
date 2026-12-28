package ru.nsu.issuetracker.project.exception;

import java.util.List;

public class ProjectValidationException extends ProjectOperationException {
    public ProjectValidationException(List<Violation> errors) {
        super(400, "VALIDATION_ERROR", "Проверьте поля формы", errors);
    }
}
