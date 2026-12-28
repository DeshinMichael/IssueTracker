package ru.nsu.issuetracker.notification;

public interface NotificationGateway {
    DeliveryStatus sendLink(String recipient, String projectName, String token);

    void notifyDeclined(Declined event);

    record Declined(String initiatorEmail, String inviteeEmail, String projectName) { }
}
