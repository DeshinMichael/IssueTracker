package ru.nsu.issuetracker.task.management.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TaskCard(UUID id, String title, UUID columnId, int position, String priority,
        List<TaskPerson> assignees, List<String> tags, Instant dueDate, Instant createdAt) { }
