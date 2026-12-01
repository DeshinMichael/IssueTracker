package ru.nsu.issuetracker.auth.dto;

import java.time.Instant;
import java.util.UUID;
import ru.nsu.issuetracker.user.entity.User;

public record UserSummary(UUID id, String email, String name, Instant createdAt) {
    public static UserSummary from(User user) {
        return new UserSummary(user.id(), user.email(), user.displayName(), user.createdAt());
    }
}
