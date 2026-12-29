package ru.nsu.issuetracker.taskmanagement.controller;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.nsu.issuetracker.history.api.HistoryRequest;
import ru.nsu.issuetracker.project.exception.ProjectNotFoundException;
import ru.nsu.issuetracker.taskmanagement.exception.TaskException;
import ru.nsu.issuetracker.web.ApiError;
import ru.nsu.issuetracker.workflow.api.TransitionNotAllowedException;

@RestControllerAdvice(basePackages = {
        "ru.nsu.issuetracker.task", "ru.nsu.issuetracker.taskmanagement", "ru.nsu.issuetracker.taskboard"
})
public class TaskExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(TaskExceptionHandler.class);

    @ExceptionHandler(TaskException.class)
    ResponseEntity<ApiError> task(TaskException error) {
        return ResponseEntity.status(error.status()).body(error.error());
    }

    @ExceptionHandler(TransitionNotAllowedException.class)
    ResponseEntity<ApiError> invalidTransition() {
        return ResponseEntity.status(422).body(new ApiError(
                "TRANSITION_NOT_ALLOWED", "Переход между колонками запрещён", List.of()));
    }

    @ExceptionHandler(ProjectNotFoundException.class)
    ResponseEntity<ApiError> project() {
        return ResponseEntity.status(404).body(new ApiError("PROJECT_NOT_FOUND", "Проект не найден", List.of()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden() {
        return ResponseEntity.status(403).body(new ApiError("FORBIDDEN", "Недостаточно прав", List.of()));
    }

    @ExceptionHandler({HistoryRequest.InvalidQuery.class, HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class})
    ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "Некорректный запрос", List.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> internalError(Exception error) {
        LOGGER.error("Task request failed", error);
        return ResponseEntity.internalServerError().body(new ApiError("INTERNAL_ERROR", "Ошибка сервера", List.of()));
    }
}
