package ru.nsu.issuetracker.security.local;

import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("issuetracker.local")
public record LocalUserProperties(boolean enabled, UUID userId) {
    public LocalUserProperties {
        if (enabled && userId == null) {
            throw new IllegalArgumentException("Local mode requires issuetracker.local.user-id");
        }
    }
}
