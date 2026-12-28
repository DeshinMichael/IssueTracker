package ru.nsu.issuetracker.projectaccess.api;

import java.util.UUID;

public interface MemberAssignments {
    void unassignMember(UUID projectId, UUID userId);
}
