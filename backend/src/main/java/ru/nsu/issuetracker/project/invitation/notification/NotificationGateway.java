package ru.nsu.issuetracker.project.invitation.notification;

import ru.nsu.issuetracker.project.invitation.service.InvitationService.Declined;
import ru.nsu.issuetracker.project.invitation.service.InvitationService.SendLink;

public interface NotificationGateway {
    void sendLink(SendLink event);
    void notifyDeclined(Declined event);
}
