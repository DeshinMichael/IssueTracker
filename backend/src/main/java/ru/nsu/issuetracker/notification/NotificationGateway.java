package ru.nsu.issuetracker.notification;

import ru.nsu.issuetracker.invitation.entity.DeliveryStatus;
import ru.nsu.issuetracker.invitation.entity.Invitation;
import ru.nsu.issuetracker.invitation.service.InvitationService.Declined;

public interface NotificationGateway {
    DeliveryStatus sendLink(Invitation invitation, String token);
    void notifyDeclined(Declined event);
}
