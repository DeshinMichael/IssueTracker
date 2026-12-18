package ru.nsu.issuetracker.task.board.dto;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.util.MultiValueMap;
import ru.nsu.issuetracker.task.management.dto.TaskFilter;
import ru.nsu.issuetracker.task.management.dto.TaskFilter.SortBy;
import ru.nsu.issuetracker.task.management.dto.TaskRequestIds;
import ru.nsu.issuetracker.task.management.exception.TaskException;

public final class BoardRequest {
    private static final Set<String> PARAMETERS = Set.of("search", "priority", "assigneeId", "tag", "tagMode",
            "dueAfter", "dueBefore", "overdue", "sortBy", "sortOrder");

    private BoardRequest() { }

    public static TaskFilter parse(MultiValueMap<String, String> query) {
        query.forEach((key, values) -> {
            if (!PARAMETERS.contains(key) || values.isEmpty() || (!key.equals("tag") && values.size() != 1)
                    || values.stream().anyMatch(value -> value == null || value.indexOf('\0') >= 0)) {
                throw invalid();
            }
        });
        var values = query.toSingleValueMap();
        var search = values.containsKey("search") ? text(values.get("search"), 100) : null;
        var priorities = csv(values.get("priority"));
        if (!Set.of("LOW", "NORMAL", "HIGH", "CRITICAL").containsAll(priorities)) {
            throw invalid();
        }
        var assignees = csv(values.get("assigneeId"));
        boolean unassigned = assignees.remove("unassigned");
        var ids = new HashSet<UUID>();
        for (var value : assignees) {
            ids.add(TaskRequestIds.parse(value));
        }
        var tags = new HashSet<String>();
        for (var tag : query.getOrDefault("tag", List.of())) {
            tags.add(text(tag, 30));
        }
        try {
            var after = time(values.get("dueAfter"));
            var before = time(values.get("dueBefore"));
            if (after != null && before != null && after.isAfter(before)) {
                throw invalid();
            }
            boolean overdue = switch (values.getOrDefault("overdue", "false")) {
                case "true" -> true;
                case "false" -> false;
                default -> throw invalid();
            };
            var sortBy = switch (values.getOrDefault("sortBy", "position")) {
                case "position" -> SortBy.POSITION;
                case "priority" -> SortBy.PRIORITY;
                case "dueDate" -> SortBy.DUE_DATE;
                case "createdAt" -> SortBy.CREATED_AT;
                case "updatedAt" -> SortBy.UPDATED_AT;
                case "title" -> SortBy.TITLE;
                default -> throw invalid();
            };
            return new TaskFilter(search, priorities, ids, unassigned, tags,
                    TaskFilter.TagMode.valueOf(values.getOrDefault("tagMode", "ANY")), after, before, overdue,
                    sortBy, TaskFilter.SortOrder.valueOf(values.getOrDefault("sortOrder", "ASC")));
        } catch (IllegalArgumentException | DateTimeException error) {
            throw invalid();
        }
    }

    private static Set<String> csv(String value) {
        return value == null ? new HashSet<>() : new HashSet<>(List.of(value.split(",", -1)));
    }

    private static String text(String value, int max) {
        var clean = value.trim();
        if (clean.isBlank() || clean.codePointCount(0, clean.length()) > max) {
            throw invalid();
        }
        return clean;
    }

    private static Instant time(String value) {
        if (value == null) {
            return null;
        }
        var timestamp = OffsetDateTime.parse(value);
        if (!timestamp.getOffset().equals(ZoneOffset.UTC) || timestamp.getYear() < 1 || timestamp.getYear() > 9999) {
            throw invalid();
        }
        return timestamp.toInstant();
    }

    private static TaskException invalid() {
        return new TaskException(400, "INVALID_REQUEST");
    }
}
