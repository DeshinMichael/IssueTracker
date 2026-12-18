package ru.nsu.issuetracker.task.management.dto;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record TaskFilter(String search, Set<String> priorities, Set<UUID> assigneeIds, boolean unassigned,
        Set<String> tags, TagMode tagMode, Instant dueAfter, Instant dueBefore, boolean overdue,
        SortBy sortBy, SortOrder sortOrder) {

    public TaskFilter {
        priorities = Set.copyOf(priorities);
        assigneeIds = Set.copyOf(assigneeIds);
        tags = Set.copyOf(tags);
    }

    public enum TagMode { ANY, ALL }
    public enum SortOrder { ASC, DESC }
    public enum SortBy { POSITION, PRIORITY, DUE_DATE, CREATED_AT, UPDATED_AT, TITLE }
}
