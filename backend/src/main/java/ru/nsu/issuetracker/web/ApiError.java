package ru.nsu.issuetracker.web;

import java.util.List;

public record ApiError(String code, String message, List<FieldError> fieldErrors) {
    public record FieldError(String field, String code, String message) { }
}
