package ru.nsu.issuetracker.project.management.dto;

import java.util.ArrayList;
import ru.nsu.issuetracker.project.management.exception.ProjectValidationException;
import ru.nsu.issuetracker.web.ApiError;

public record CreateProjectRequest(String name, String description) {
    public CreateProjectRequest normalized() {
        String cleanName = name == null ? null : name.trim();
        String cleanDescription = description == null ? null : description.trim();
        if (cleanDescription != null && cleanDescription.isEmpty()) {
            cleanDescription = null;
        }
        var errors = new ArrayList<ApiError.FieldError>();
        if (cleanName == null || cleanName.isBlank()) {
            errors.add(new ApiError.FieldError("name", "REQUIRED", "Укажите название проекта, чтобы продолжить."));
        } else if (cleanName.codePointCount(0, cleanName.length()) > 120) {
            errors.add(new ApiError.FieldError("name", "TOO_LONG", "Название должно содержать не более 120 символов."));
        }
        if (cleanDescription != null && cleanDescription.codePointCount(0, cleanDescription.length()) > 2000) {
            errors.add(new ApiError.FieldError("description", "TOO_LONG", "Описание должно содержать не более 2000 символов."));
        }
        if (!errors.isEmpty()) {
            throw new ProjectValidationException(errors);
        }
        return new CreateProjectRequest(cleanName, cleanDescription);
    }
}
