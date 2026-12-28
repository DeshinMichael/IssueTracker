package ru.nsu.issuetracker.projectaccess.api;

import java.util.UUID;

public interface RoleInvitations {
    boolean hasActiveInvitation(UUID projectId, UUID roleId);
}
