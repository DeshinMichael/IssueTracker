package ru.nsu.issuetracker.project;

import java.util.List;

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
