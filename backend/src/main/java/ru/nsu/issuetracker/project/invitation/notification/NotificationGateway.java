package ru.nsu.issuetracker.project.invitation.notification;

import ru.nsu.issuetracker.project.invitation.entity.DeliveryStatus;
import ru.nsu.issuetracker.project.invitation.entity.Invitation;
import ru.nsu.issuetracker.project.invitation.service.InvitationService.Declined;

public interface NotificationGateway {
    DeliveryStatus sendLink(Invitation invitation, String token);
    void notifyDeclined(Declined event);
}
