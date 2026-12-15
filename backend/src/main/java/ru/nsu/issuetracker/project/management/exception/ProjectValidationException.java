package ru.nsu.issuetracker.project.management.exception;

import java.util.List;
import ru.nsu.issuetracker.web.ApiError;

public class ProjectValidationException extends RuntimeException {
    private final List<ApiError.FieldError> errors;

    public ProjectValidationException(List<ApiError.FieldError> errors) {
        super("Project validation failed");
        this.errors = List.copyOf(errors);
    }

    public List<ApiError.FieldError> errors() {
        return errors;
    }
}
