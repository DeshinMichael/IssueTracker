package ru.nsu.issuetracker.project.management.exception;

import java.util.List;
import ru.nsu.issuetracker.web.ApiError;

public class ProjectRoleException extends RuntimeException {
    private final int status;
    private final String code;

    public ProjectRoleException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() { return status; }
    public ApiError error() { return new ApiError(code, getMessage(), List.of()); }
}
