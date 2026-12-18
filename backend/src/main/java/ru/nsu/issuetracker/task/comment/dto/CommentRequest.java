package ru.nsu.issuetracker.task.comment.dto;

import ru.nsu.issuetracker.task.management.exception.TaskException;

public record CommentRequest(String text) {
    public String normalized() {
        if (text == null || text.isBlank()) {
            throw TaskException.invalidField("text", "REQUIRED");
        }
        if (text.indexOf('\0') >= 0) {
            throw TaskException.invalidField("text", "INVALID_FORMAT");
        }
        var clean = text.strip();
        if (clean.codePointCount(0, clean.length()) > 5000) {
            throw TaskException.invalidField("text", "TOO_LONG");
        }
        return clean;
    }
}
