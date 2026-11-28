package ru.nsu.issuetracker.project.dto;

import java.util.ArrayList;
import ru.nsu.issuetracker.project.exception.ProjectValidationException;
import ru.nsu.issuetracker.web.ApiError;

public record CreateProjectRequest(String name, String description, String boardType) {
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
        if (boardType == null || boardType.isBlank()) {
            errors.add(new ApiError.FieldError("boardType", "REQUIRED", "Укажите тип доски."));
        } else if (!"BASIC".equals(boardType)) {
            errors.add(new ApiError.FieldError("boardType", "UNSUPPORTED_VALUE", "Поддерживается только тип BASIC."));
        }
        if (!errors.isEmpty()) {
            throw new ProjectValidationException(errors);
        }
        return new CreateProjectRequest(cleanName, cleanDescription, boardType);
    }
}
