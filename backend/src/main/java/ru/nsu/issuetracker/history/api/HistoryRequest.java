package ru.nsu.issuetracker.history.api;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.util.MultiValueMap;
import ru.nsu.issuetracker.history.model.EventType;

public record HistoryRequest(UUID actorId, HistoryFilter filter) {
    public static class InvalidQuery extends RuntimeException { }

    public static HistoryRequest project(MultiValueMap<String, String> query) {
        return parse(query, Set.of("limit", "offset", "eventType", "from", "to", "actorId"));
    }

    public static HistoryFilter member(MultiValueMap<String, String> query) {
        return parse(query, Set.of("limit", "offset", "eventType", "from", "to")).filter();
    }

    public static HistoryFilter task(MultiValueMap<String, String> query) {
        return parse(query, Set.of("limit", "offset")).filter();
    }

    private static HistoryRequest parse(MultiValueMap<String, String> query, Set<String> allowed) {
        if (!allowed.containsAll(query.keySet())
                || query.values().stream().anyMatch(values -> values.size() != 1 || values.getFirst() == null)) {
            throw new InvalidQuery();
        }
        try {
            var values = query.toSingleValueMap();
            int limit = Integer.parseInt(values.getOrDefault("limit", "50"));
            int offset = Integer.parseInt(values.getOrDefault("offset", "0"));
            var actor = values.get("actorId");
            var actorId = actor == null ? null : UUID.fromString(actor);
            if (actorId != null && !actorId.toString().equalsIgnoreCase(actor)) {
                throw new InvalidQuery();
            }
            Set<EventType> types = values.containsKey("eventType")
                    ? Arrays.stream(values.get("eventType").split(",", -1)).map(EventType::valueOf).collect(Collectors.toSet())
                    : Set.of();
            return new HistoryRequest(actorId, new HistoryFilter(limit, offset, types,
                    time(values.get("from")), time(values.get("to"))));
        } catch (IllegalArgumentException | DateTimeException error) {
            throw new InvalidQuery();
        }
    }

    private static Instant time(String value) {
        if (value == null) {
            return null;
        }
        var timestamp = OffsetDateTime.parse(value);
        if (!timestamp.getOffset().equals(ZoneOffset.UTC) || timestamp.getYear() < 1 || timestamp.getYear() > 9999) {
            throw new InvalidQuery();
        }
        return timestamp.toInstant();
    }
}
