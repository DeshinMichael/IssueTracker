package ru.nsu.issuetracker.auth.controller;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.nsu.issuetracker.auth.exception.AuthException;
import ru.nsu.issuetracker.web.ApiError;

@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(AuthExceptionHandler.class);

    @ExceptionHandler(AuthException.class)
    ResponseEntity<ApiError> auth(AuthException error) {
        return ResponseEntity.status(error.status()).body(error.error());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class})
    ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "Некорректный запрос", List.of()));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> internalError(Exception error) {
        LOGGER.error("Authentication request failed", error);
        return ResponseEntity.internalServerError().body(new ApiError("INTERNAL_ERROR", "Ошибка сервера", List.of()));
    }
}
