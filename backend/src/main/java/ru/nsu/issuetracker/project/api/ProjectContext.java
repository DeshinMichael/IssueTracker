package ru.nsu.issuetracker.project.api;

import java.time.Instant;
import java.util.UUID;

public record ProjectContext(UUID projectId, String projectName, String description, Instant createdAt,
        UUID roleId, String roleName, boolean hasAllPermissions, long boardVersion) { }
