package ru.nsu.issuetracker.task.comment.entity;

import java.time.Instant;
import java.util.UUID;
import ru.nsu.issuetracker.task.management.dto.TaskPerson;

public record Comment(UUID id, UUID taskId, TaskPerson author, String text, boolean isEdited,
        Instant createdAt, Instant updatedAt) { }
