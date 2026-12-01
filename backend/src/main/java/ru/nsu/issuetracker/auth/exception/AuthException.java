package ru.nsu.issuetracker.auth.exception;

import java.util.List;
import ru.nsu.issuetracker.web.ApiError;

public class AuthException extends RuntimeException {
    private final int status;
    private final String code;
    private final List<ApiError.FieldError> errors;

    public AuthException(int status, String code, List<ApiError.FieldError> errors) {
        super(switch (code) {
            case "VALIDATION_ERROR" -> "Проверьте поля формы";
            case "EMAIL_ALREADY_EXISTS" -> "Пользователь с таким email уже существует";
            case "INVALID_CREDENTIALS" -> "Неверный email или пароль";
            default -> "Требуется вход";
        });
        this.status = status;
        this.code = code;
        this.errors = List.copyOf(errors);
    }

    public int status() {
        return status;
    }

    public ApiError error() {
        return new ApiError(code, getMessage(), errors);
    }
}
