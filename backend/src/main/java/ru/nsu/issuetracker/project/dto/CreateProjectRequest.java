package ru.nsu.issuetracker.project.dto;

import java.util.ArrayList;
import ru.nsu.issuetracker.project.exception.ProjectOperationException.Violation;
import ru.nsu.issuetracker.project.exception.ProjectValidationException;

public record CreateProjectRequest(String name, String description) {
    public CreateProjectRequest normalized() {
        String cleanName = name == null ? null : name.trim();
        String cleanDescription = description == null ? null : description.trim();
        if (cleanDescription != null && cleanDescription.isEmpty()) {
            cleanDescription = null;
        }
        var errors = new ArrayList<Violation>();
        if (cleanName == null || cleanName.isBlank()) {
            errors.add(new Violation("name", "REQUIRED", "Укажите название проекта, чтобы продолжить."));
        } else if (cleanName.codePointCount(0, cleanName.length()) > 120) {
            errors.add(new Violation("name", "TOO_LONG", "Название должно содержать не более 120 символов."));
        }
        if (cleanDescription != null && cleanDescription.codePointCount(0, cleanDescription.length()) > 2000) {
            errors.add(new Violation("description", "TOO_LONG", "Описание должно содержать не более 2000 символов."));
        }
        if (!errors.isEmpty()) {
            throw new ProjectValidationException(errors);
        }
        return new CreateProjectRequest(cleanName, cleanDescription);
    }
}
