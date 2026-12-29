package ru.nsu.issuetracker.invitation.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import ru.nsu.issuetracker.notification.DeliveryStatus;
import ru.nsu.issuetracker.project.entity.Project;
import ru.nsu.issuetracker.projectaccess.entity.ProjectRole;
import ru.nsu.issuetracker.user.entity.User;

@Entity
@Table(name = "project_invitations")
public class Invitation {
    @Id
    private UUID id;
    @ManyToOne
    private Project project;
    @ManyToOne
    private User initiator;
    private UUID inviteeId;
    private String email;
    private UUID roleId;
    private String roleName;
    private String tokenHash;
    @Enumerated(EnumType.STRING)
    private InvitationState status;
    @Enumerated(EnumType.STRING)
    private DeliveryStatus deliveryStatus;
    private Instant createdAt;
    private Instant expiresAt;

    protected Invitation() { }

    public Invitation(Project project, User initiator, User invitee, ProjectRole role, String tokenHash, Instant now) {
        this.id = UUID.randomUUID();
        this.project = project;
        this.initiator = initiator;
        this.inviteeId = invitee.id();
        this.email = invitee.email();
        this.roleId = role.id();
        this.roleName = role.name();
        this.status = InvitationState.PENDING;
        this.createdAt = now.truncatedTo(ChronoUnit.MICROS);
        this.expiresAt = createdAt.plus(7, ChronoUnit.DAYS);
        prepareDelivery(tokenHash);
    }

    public InvitationState status(Instant now) {
        return status == InvitationState.PENDING && !now.isBefore(expiresAt) ? InvitationState.EXPIRED : status;
    }

    public void prepareDelivery(String hash) {
        tokenHash = hash;
        deliveryStatus = DeliveryStatus.PENDING;
    }

    public void revoke() { status = InvitationState.REVOKED; }
    public void reply(boolean accepted) { status = accepted ? InvitationState.ACCEPTED : InvitationState.DECLINED; }

    public UUID id() { return id; }
    public Project project() { return project; }
    public User initiator() { return initiator; }
    public UUID inviteeId() { return inviteeId; }
    public String email() { return email; }
    public UUID roleId() { return roleId; }
    public String roleName() { return roleName; }
    public DeliveryStatus deliveryStatus() { return deliveryStatus; }
    public Instant createdAt() { return createdAt; }
    public Instant expiresAt() { return expiresAt; }
}
