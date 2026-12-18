package ru.nsu.issuetracker.history.api;

import java.time.Instant;
import java.util.Set;
import ru.nsu.issuetracker.history.model.EventType;

public record HistoryFilter(int limit, int offset, Set<EventType> types, Instant from, Instant to) {
    public HistoryFilter {
        types = Set.copyOf(types);
        if (limit < 1 || limit > 100 || offset < 0 || (from != null && to != null && from.isAfter(to))) {
            throw new IllegalArgumentException("Invalid history filter");
        }
    }
}
