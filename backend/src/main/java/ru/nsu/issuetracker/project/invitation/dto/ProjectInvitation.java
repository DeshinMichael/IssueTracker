package ru.nsu.issuetracker.project.invitation.dto;

import java.time.Instant;
import java.util.UUID;
import ru.nsu.issuetracker.project.invitation.entity.DeliveryStatus;
import ru.nsu.issuetracker.project.invitation.entity.Invitation;
import ru.nsu.issuetracker.project.invitation.entity.InvitationState;

public record ProjectInvitation(UUID id, UUID projectId, String email, Reference role, Reference invitedBy,
        InvitationState status, DeliveryStatus deliveryStatus, Instant expiresAt, Instant createdAt) {
    public record Reference(UUID id, String name) { }

    public static ProjectInvitation from(Invitation invitation) {
        return from(invitation, invitation.deliveryStatus());
    }

    public static ProjectInvitation from(Invitation invitation, DeliveryStatus deliveryStatus) {
        var sender = invitation.initiator();
        return new ProjectInvitation(invitation.id(), invitation.project().id(), invitation.email(),
                new Reference(invitation.roleId(), invitation.roleName()), new Reference(sender.id(), sender.displayName()),
                invitation.status(Instant.now()), deliveryStatus, invitation.expiresAt(), invitation.createdAt());
    }
}
