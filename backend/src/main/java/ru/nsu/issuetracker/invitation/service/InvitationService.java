package ru.nsu.issuetracker.invitation.service;

import jakarta.validation.Validator;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.invitation.dto.CreateInvitation;
import ru.nsu.issuetracker.invitation.dto.ProjectInvitation;
import ru.nsu.issuetracker.invitation.dto.ProjectInvitation.Reference;
import ru.nsu.issuetracker.invitation.entity.Invitation;
import ru.nsu.issuetracker.invitation.entity.InvitationState;
import ru.nsu.issuetracker.invitation.repository.InvitationRepository;
import ru.nsu.issuetracker.notification.NotificationGateway;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.dto.ProjectSummary;
import ru.nsu.issuetracker.project.exception.ProjectOperationException;
import ru.nsu.issuetracker.project.repository.ProjectRepository;
import ru.nsu.issuetracker.projectaccess.api.RoleInvitations;
import ru.nsu.issuetracker.projectaccess.entity.ProjectMember;
import ru.nsu.issuetracker.projectaccess.entity.ProjectMemberId;
import ru.nsu.issuetracker.projectaccess.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.projectaccess.repository.ProjectRoleRepository;
import ru.nsu.issuetracker.projectaccess.service.PermissionService;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.user.repository.UserRepository;

@Service
public class InvitationService implements RoleInvitations {
    private final InvitationRepository invitations;
    private final ProjectAccess access;
    private final PermissionService permissions;
    private final ProjectRepository projects;
    private final ProjectRoleRepository roles;
    private final ProjectMemberRepository members;
    private final UserRepository users;
    private final CurrentActor actor;
    private final Validator validator;
    private final HistoryWriter history;
    private final TransactionTemplate transactions;
    private final NotificationGateway notifications;
    private final ApplicationEventPublisher events;

    public InvitationService(InvitationRepository invitations, ProjectAccess access, PermissionService permissions,
            ProjectRepository projects, ProjectRoleRepository roles, ProjectMemberRepository members,
            UserRepository users, CurrentActor actor, Validator validator, ApplicationEventPublisher events,
            HistoryWriter history, TransactionTemplate transactions, NotificationGateway notifications) {
        this.transactions = transactions;
        this.notifications = notifications;
        this.history = history;
        this.invitations = invitations;
        this.access = access;
        this.permissions = permissions;
        this.projects = projects;
        this.roles = roles;
        this.members = members;
        this.users = users;
        this.actor = actor;
        this.validator = validator;
        this.events = events;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hasActiveInvitation(UUID projectId, UUID roleId) {
        invitations.expire(projectId, Instant.now());
        return invitations.hasPendingRole(projectId, roleId);
    }

    public ProjectInvitation invite(UUID projectId, CreateInvitation request) {
        var token = InvitationToken.generate();
        var invitation = transactions.execute(tx -> create(projectId, request, InvitationToken.hash(token)));
        return deliver(invitation, token);
    }

    public ProjectInvitation resend(UUID projectId, UUID id) {
        var token = InvitationToken.generate();
        var invitation = transactions.execute(tx -> {
            var active = activeForManager(projectId, id);
            active.prepareDelivery(InvitationToken.hash(token));
            return active;
        });
        return deliver(invitation, token);
    }

    private ProjectInvitation deliver(Invitation invitation, String token) {
        var result = notifications.sendLink(invitation.email(), invitation.project().name(), token);
        invitations.finishDelivery(invitation.id(), InvitationToken.hash(token), result);
        return ProjectInvitation.from(invitation, result);
    }

    private Invitation create(UUID projectId, CreateInvitation request, String hash) {
        var context = access.lockForChange(projectId, ProjectAction.INVITE_MEMBER, PermissionScope.project(projectId));
        if (!validator.validate(request).isEmpty()) {
            throw new ProjectOperationException(400, "VALIDATION_ERROR", "Проверьте email");
        }
        var role = (request.roleId() == null
                ? roles.findByProjectIdAndIsSystemTrueAndHasAllPermissionsFalse(projectId)
                : roles.findByProjectIdAndId(projectId, request.roleId()))
                .orElseThrow(() -> new ProjectOperationException(404, "ROLE_NOT_FOUND", "Роль не найдена"));
        permissions.requireAssignment(context, role, false);
        var recipient = users.findByEmail(request.email())
                .orElseThrow(() -> new ProjectOperationException(404, "USER_NOT_FOUND", "Пользователь не найден"));
        if (members.existsById(new ProjectMemberId(projectId, recipient.id()))) {
            throw new ProjectOperationException(409, "MEMBER_ALREADY_EXISTS", "Пользователь уже состоит в проекте");
        }
        var now = Instant.now();
        invitations.expire(projectId, now);
        if (invitations.hasPending(projectId, request.email())) {
            throw new ProjectOperationException(409, "INVITATION_ALREADY_EXISTS", "Приглашение уже отправлено");
        }
        return invitations.save(new Invitation(projects.findById(projectId).orElseThrow(),
                users.findById(actor.id()).orElseThrow(), recipient, role, hash, now));
    }

    @Transactional(readOnly = true)
    public List<ProjectInvitation> list(UUID projectId, InvitationState status) {
        access.require(projectId, ProjectAction.INVITE_MEMBER, PermissionScope.project(projectId));
        return invitations.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(ProjectInvitation::from).filter(item -> status == null || item.status() == status).toList();
    }

    @Transactional(readOnly = true)
    public List<Incoming> incoming() {
        var user = users.findById(actor.id()).orElseThrow();
        return invitations.incoming(user.id(), user.email(), Instant.now()).stream().map(i -> {
            var project = i.project();
            var details = ProjectInvitation.from(i);
            return new Incoming(i.id(), new ProjectInfo(project.id(), project.name(), project.description()),
                    details.role(), details.invitedBy(), i.expiresAt());
        }).toList();
    }

    @Transactional(readOnly = true)
    public Preview preview(String token) {
        var invitation = invitations.findByTokenHash(InvitationToken.hash(token)).orElseThrow(InvitationService::missing);
        var project = invitation.project();
        return new Preview(invitation.id(), new Reference(project.id(), project.name()),
                new Reference(invitation.roleId(), invitation.roleName()), invitation.status(Instant.now()),
                invitation.expiresAt());
    }

    @Transactional
    public void revoke(UUID projectId, UUID id) {
        activeForManager(projectId, id).revoke();
    }

    private Invitation activeForManager(UUID projectId, UUID id) {
        access.lockForChange(projectId, ProjectAction.INVITE_MEMBER, PermissionScope.project(projectId));
        var invitation = invitations.findById(id).filter(i -> i.project().id().equals(projectId))
                .orElseThrow(InvitationService::missing);
        requirePending(invitation);
        return invitation;
    }

    @Transactional
    public ProjectSummary respond(UUID invitationId, boolean accepted) {
        return reply(invitationId, null, accepted);
    }

    @Transactional
    public ProjectSummary respondByToken(String token, boolean accepted) {
        return reply(null, InvitationToken.hash(token), accepted);
    }

    private ProjectSummary reply(UUID id, String hash, boolean accept) {
        var projectId = invitations.lockProject(id, hash).orElseThrow(InvitationService::missing);
        var invitation = (id == null ? invitations.findByTokenHash(hash) : invitations.findById(id))
                .orElseThrow(InvitationService::missing);
        var user = users.findById(actor.id()).orElseThrow();
        if (!invitation.inviteeId().equals(user.id()) || !invitation.email().equals(user.email())) {
            if (id != null) {
                throw missing();
            }
            throw new ProjectOperationException(403, "INVITATION_EMAIL_MISMATCH", "Приглашение адресовано другому пользователю");
        }
        requirePending(invitation);
        var memberId = new ProjectMemberId(projectId, user.id());
        if (members.existsById(memberId)) {
            throw new ProjectOperationException(409, "MEMBER_ALREADY_EXISTS", "Пользователь уже состоит в проекте");
        }
        invitation.reply(accept);
        if (!accept) {
            events.publishEvent(new NotificationGateway.Declined(invitation.initiator().email(),
                    invitation.email(), invitation.project().name()));
            return null;
        }
        var role = roles.findByProjectIdAndId(projectId, invitation.roleId()).orElseThrow();
        members.save(new ProjectMember(memberId, role.id()));
        projects.advanceBoardVersion(projectId);
        history.record(EventType.MEMBER_JOINED, projectId, user.id(), user.displayName(), null,
                List.of(history.change("roleId", null, role.id()), history.change("roleName", null, role.name())));
        return ProjectSummary.from(invitation.project(),
                new ProjectSummary.UserRole(role.id(), role.name(), role.hasAllPermissions()));
    }


    private static void requirePending(Invitation invitation) {
        if (invitation.status(Instant.now()) != InvitationState.PENDING) {
            throw new ProjectOperationException(409, "CONFLICT_STATE", "Приглашение больше не активно");
        }
    }

    private static ProjectOperationException missing() {
        return new ProjectOperationException(404, "INVITATION_NOT_FOUND", "Приглашение не найдено");
    }

    public record ProjectInfo(UUID id, String name, String description) { }
    public record Incoming(UUID id, ProjectInfo project, Reference role, Reference invitedBy, Instant expiresAt) { }
    public record Preview(UUID id, Reference project, Reference role, InvitationState status, Instant expiresAt) { }
}
