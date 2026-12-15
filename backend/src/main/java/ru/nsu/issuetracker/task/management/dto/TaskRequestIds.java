package ru.nsu.issuetracker.task.management.dto;

import java.util.UUID;
import ru.nsu.issuetracker.task.management.exception.TaskException;

public final class TaskRequestIds {
    private TaskRequestIds() { }

    public static UUID parse(String value) {
        try {
            var id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) {
                throw new IllegalArgumentException();
            }
            return id;
        } catch (IllegalArgumentException | NullPointerException error) {
            throw new TaskException(400, "INVALID_REQUEST");
        }
    }
}
