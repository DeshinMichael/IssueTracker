package ru.nsu.issuetracker.project.api;

import java.util.Collection;
import java.util.UUID;

public interface ProjectMembers {
    boolean areMembers(UUID projectId, Collection<UUID> userIds);
}
