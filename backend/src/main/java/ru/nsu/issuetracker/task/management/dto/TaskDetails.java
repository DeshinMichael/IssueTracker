package ru.nsu.issuetracker.task.management.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TaskDetails(UUID id, UUID projectId, UUID columnId, String title, String description,
        String priority, List<TaskPerson> assignees, List<String> tags, Instant dueDate, int position,
        TaskPerson creator, Instant createdAt, Instant updatedAt) { }
