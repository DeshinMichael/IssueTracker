package ru.nsu.issuetracker.project.controller;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.nsu.issuetracker.project.exception.InvalidConfirmationException;
import ru.nsu.issuetracker.history.api.HistoryRequest;
import ru.nsu.issuetracker.project.exception.ProjectNotFoundException;
import ru.nsu.issuetracker.project.exception.ProjectValidationException;
import ru.nsu.issuetracker.project.exception.ProjectRoleException;
import ru.nsu.issuetracker.web.ApiError;

@RestControllerAdvice(basePackages = {
        "ru.nsu.issuetracker.project", "ru.nsu.issuetracker.projectaccess",
        "ru.nsu.issuetracker.invitation", "ru.nsu.issuetracker.workflow"
})
public class ProjectExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProjectExceptionHandler.class);

    @ExceptionHandler(ProjectValidationException.class)
    ResponseEntity<ApiError> validation(ProjectValidationException error) {
        return ResponseEntity.badRequest().body(new ApiError(
                "VALIDATION_ERROR", "Проверьте поля формы", error.errors()));
    }

    @ExceptionHandler({HistoryRequest.InvalidQuery.class, HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            HttpMediaTypeNotSupportedException.class})
    ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest().body(new ApiError(
                "INVALID_REQUEST", "Некорректный запрос", List.of()));
    }

    @ExceptionHandler(ProjectRoleException.class)
    ResponseEntity<ApiError> roleError(ProjectRoleException error) {
        return ResponseEntity.status(error.status()).body(error.error());
    }

    @ExceptionHandler(InvalidConfirmationException.class)
    ResponseEntity<ApiError> invalidConfirmation() {
        return ResponseEntity.badRequest().body(new ApiError(
                "INVALID_CONFIRMATION", "Название проекта не совпадает", List.of()));
    }

    @ExceptionHandler(ProjectNotFoundException.class)
    ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(404).body(new ApiError(
                "PROJECT_NOT_FOUND", "Проект не найден", List.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> internalError(Exception error) {
        LOGGER.error("Project request failed", error);
        return ResponseEntity.internalServerError().body(new ApiError(
                "INTERNAL_ERROR", "Не удалось выполнить запрос", List.of()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden() {
        return ResponseEntity.status(403).body(new ApiError("FORBIDDEN", "Недостаточно прав", List.of()));
    }
}
