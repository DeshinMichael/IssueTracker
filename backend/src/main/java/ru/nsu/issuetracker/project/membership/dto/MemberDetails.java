package ru.nsu.issuetracker.project.membership.dto;

import java.time.Instant;
import java.util.UUID;
import ru.nsu.issuetracker.project.membership.repository.MemberWithRole;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public record MemberDetails(User user, Role role, Instant joinedAt) {
    public record User(UUID id, String email, String name) { }
    public record Role(UUID id, String name, boolean hasAllPermissions) { }

    public static MemberDetails from(MemberWithRole row, ProjectRole role) {
        return new MemberDetails(new User(row.member().id().userId(), row.email(), row.name()),
                new Role(role.id(), role.name(), role.hasAllPermissions()), row.member().joinedAt());
    }
}
