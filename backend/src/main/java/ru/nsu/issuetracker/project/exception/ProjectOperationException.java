package ru.nsu.issuetracker.project.exception;

import java.util.List;

public class ProjectOperationException extends RuntimeException {
    private final int status;
    private final String code;
    private final List<Violation> violations;

    public ProjectOperationException(int status, String code, String message) {
        this(status, code, message, List.of());
    }

    protected ProjectOperationException(int status, String code, String message, List<Violation> violations) {
        super(message);
        this.status = status;
        this.code = code;
        this.violations = List.copyOf(violations);
    }

    public int status() { return status; }
    public String code() { return code; }
    public List<Violation> violations() { return violations; }

    public record Violation(String field, String code, String message) { }
}
