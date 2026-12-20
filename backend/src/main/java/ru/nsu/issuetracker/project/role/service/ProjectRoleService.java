package ru.nsu.issuetracker.project.role.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.invitation.repository.InvitationRepository;
import ru.nsu.issuetracker.project.management.exception.ProjectRoleException;
import ru.nsu.issuetracker.project.membership.service.ProjectMemberService;
import ru.nsu.issuetracker.project.role.dto.CreateRoleRequest;
import ru.nsu.issuetracker.project.role.dto.RoleDetails;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;
import ru.nsu.issuetracker.project.role.repository.ProjectRoleRepository;
import ru.nsu.issuetracker.project.permission.service.PermissionService;
import tools.jackson.databind.JsonNode;

@Service
public class ProjectRoleService {
    private final ProjectRoleRepository roles;
    private final InvitationRepository invitations;
    private final ProjectAccess access;
    private final BoardRevision revisions;
    private final ProjectMemberService members;
    private final HistoryWriter history;
    private final PermissionService permissions;

    public ProjectRoleService(ProjectRoleRepository roles, ProjectAccess access, ProjectMemberService members,
            HistoryWriter history, PermissionService permissions, InvitationRepository invitations, BoardRevision revisions) {
        this.invitations = invitations;
        this.permissions = permissions;
        this.members = members;
        this.history = history;
        this.roles = roles;
        this.access = access;
        this.revisions = revisions;
    }

    @Transactional
    public RoleDetails create(UUID projectId, CreateRoleRequest request) {
        var context = access.lockForChange(projectId, ProjectAction.CREATE_ROLE, PermissionScope.project(projectId));
        var input = request.normalized();
        if (roles.nameExists(projectId, input.name())) {
            throw new ProjectRoleException(409, "ROLE_NAME_ALREADY_EXISTS", "Роль с таким названием уже существует");
        }
        var role = roles.saveAndFlush(new ProjectRole(UUID.randomUUID(), projectId, input.name(), input.description(),
                false, false));
        var rules = permissions.update(context, role.id(), List.of(), input.permissions());
        var details = RoleDetails.from(role, rules);
        var changes = new ArrayList<FieldChange>();
        changes.add(history.change("name", null, role.name()));
        changes.add(history.change("description", null, role.description()));
        if (!rules.isEmpty()) {
            changes.add(history.change("permissions", null, details.permissions()));
        }
        history.record(EventType.ROLE_CREATED, projectId, role.id(), role.name(), null, changes);
        if (!input.userIds().isEmpty()) {
            members.assignInitialRoles(role, input.userIds());
        }
        revisions.advanceBoardVersion(projectId);
        return details;
    }

    @Transactional
    public RoleDetails update(UUID projectId, UUID roleId, JsonNode patch) {
        var context = access.lockForChange(projectId, ProjectAction.VIEW_ROLES, PermissionScope.project(projectId));
        var role = roles.findByProjectIdAndId(projectId, roleId)
                .orElseThrow(() -> new ProjectRoleException(404, "ROLE_NOT_FOUND", "Роль не найдена"));
        if (role.hasAllPermissions() || (role.isSystem() && patch.has("name"))) {
            throw new ProjectRoleException(403, "SYSTEM_ROLE_IMMUTABLE", "Нельзя изменить системную роль");
        }
        if (!patch.isObject() || patch.isEmpty()
                || !Set.of("name", "description", "permissions").containsAll(patch.propertyNames())
                || (patch.has("name") && !patch.get("name").isString())
                || (patch.has("description") && !patch.get("description").isString())) {
            throw new ProjectRoleException(400, "VALIDATION_ERROR", "Проверьте поля роли");
        }
        if (patch.has("name") || patch.has("description")) {
            access.require(projectId, ProjectAction.CREATE_ROLE, PermissionScope.project(projectId));
        }
        var input = new CreateRoleRequest(patch.path("name").asString(role.name()),
                patch.path("description").asString(role.description()), List.of(), patch.get("permissions"),
                false, false).normalized();
        if (roles.otherNameExists(projectId, roleId, input.name())) {
            throw new ProjectRoleException(409, "ROLE_NAME_ALREADY_EXISTS", "Роль с таким названием уже существует");
        }
        var before = permissions.read(roleId);
        var after = permissions.update(context, roleId, before, input.permissions());
        var changes = new ArrayList<FieldChange>();
        if (!role.name().equals(input.name())) {
            changes.add(history.change("name", role.name(), input.name()));
        }
        if (!Objects.equals(role.description(), input.description())) {
            changes.add(history.change("description", role.description(), input.description()));
        }
        if (!before.equals(after)) {
            changes.add(history.change("permissions", RoleDetails.from(role, before).permissions(),
                    RoleDetails.from(role, after).permissions()));
        }
        if (!changes.isEmpty()) {
            role.update(input.name(), input.description());
            revisions.advanceBoardVersion(projectId);
            history.record(EventType.ROLE_UPDATED, projectId, roleId, role.name(), null, changes);
        }
        return RoleDetails.from(role, after);
    }

    @Transactional
    public void delete(UUID projectId, UUID roleId) {
        var context = access.lockForChange(projectId, ProjectAction.CREATE_ROLE, PermissionScope.project(projectId));
        var role = roles.findByProjectIdAndId(projectId, roleId)
                .orElseThrow(() -> new ProjectRoleException(404, "ROLE_NOT_FOUND", "Роль не найдена"));
        if (role.isSystem()) {
            throw new ProjectRoleException(403, "SYSTEM_ROLE_IMMUTABLE", "Нельзя удалить системную роль");
        }
        var rules = permissions.read(roleId);
        permissions.requireRemoval(context, rules);
        invitations.expire(projectId, Instant.now());
        if (roles.isAssigned(projectId, roleId) || invitations.hasPendingRole(projectId, roleId)) {
            throw new ProjectRoleException(409, "ROLE_IN_USE", "Роль назначена участнику или указана в приглашении");
        }
        var snapshot = RoleDetails.from(role, rules);
        roles.delete(role);
        revisions.advanceBoardVersion(projectId);
        history.record(EventType.ROLE_DELETED, projectId, roleId, snapshot.name(), null, List.of(
                history.change("name", snapshot.name(), null),
                history.change("description", snapshot.description(), null),
                history.change("permissions", snapshot.permissions(), null)));
    }

    @Transactional(readOnly = true)
    public List<RoleDetails> list(UUID projectId) {
        access.require(projectId, ProjectAction.VIEW_ROLES, PermissionScope.project(projectId));
        var rules = permissions.readProject(projectId);
        return roles.findByProjectIdOrderByName(projectId).stream()
                .map(role -> RoleDetails.from(role, rules.getOrDefault(role.id(), List.of()))).toList();
    }
}
