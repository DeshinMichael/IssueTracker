package ru.nsu.issuetracker.project.invitation.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import ru.nsu.issuetracker.project.invitation.entity.DeliveryStatus;
import ru.nsu.issuetracker.project.invitation.repository.InvitationRepository;
import ru.nsu.issuetracker.project.invitation.service.InvitationService.Declined;
import ru.nsu.issuetracker.project.invitation.service.InvitationService.SendLink;

@Component
public class EmailNotificationGateway implements NotificationGateway {
    private static final Logger LOGGER = LoggerFactory.getLogger(EmailNotificationGateway.class);
    private final JavaMailSender mail;
    private final InvitationRepository invitations;
    private final String from;
    private final String frontend;

    public EmailNotificationGateway(JavaMailSender mail, InvitationRepository invitations,
            @Value("${issuetracker.mail.from}") String from, @Value("${issuetracker.frontend-url}") String frontend) {
        this.mail = mail;
        this.invitations = invitations;
        this.from = from;
        this.frontend = frontend;
    }

    @Override
    @TransactionalEventListener
    public void sendLink(SendLink event) {
        var invitation = event.invitation();
        var status = send(invitation.email(), "Приглашение в проект",
                "Вас пригласили в проект «" + invitation.project().name() + "».\n"
                        + frontend + "/invitations/" + event.token());
        invitations.finishDelivery(invitation.id(), event.hash(), status);
    }

    @Override
    @TransactionalEventListener
    public void notifyDeclined(Declined event) {
        var invitation = event.invitation();
        send(invitation.initiator().email(), "Приглашение отклонено",
                invitation.email() + " отклонил приглашение в проект «" + invitation.project().name() + "».");
    }

    private DeliveryStatus send(String recipient, String subject, String body) {
        if (recipient == null) {
            return DeliveryStatus.FAILED;
        }
        var message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        try {
            mail.send(message);
            return DeliveryStatus.SENT;
        } catch (MailException failure) {
            LOGGER.warn("Invitation notification failed: {}", failure.getClass().getSimpleName());
            return DeliveryStatus.FAILED;
        }
    }
}
