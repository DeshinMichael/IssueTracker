package ru.nsu.issuetracker.projectaccess.service;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryFilter;
import ru.nsu.issuetracker.history.api.HistoryQueries;
import ru.nsu.issuetracker.history.api.HistoryResponse;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.api.ProjectMembershipInitializer;
import ru.nsu.issuetracker.project.exception.ProjectOperationException;
import ru.nsu.issuetracker.project.exception.ProjectOperationException.Violation;
import ru.nsu.issuetracker.project.exception.ProjectValidationException;
import ru.nsu.issuetracker.projectaccess.api.MemberAssignments;
import ru.nsu.issuetracker.projectaccess.api.ProjectMembers;
import ru.nsu.issuetracker.projectaccess.dto.MemberDetails;
import ru.nsu.issuetracker.projectaccess.entity.ProjectMember;
import ru.nsu.issuetracker.projectaccess.entity.ProjectMemberId;
import ru.nsu.issuetracker.projectaccess.entity.ProjectRole;
import ru.nsu.issuetracker.projectaccess.repository.MemberWithRole;
import ru.nsu.issuetracker.projectaccess.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.projectaccess.repository.ProjectRoleRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;

@Service
public class ProjectMemberService implements ProjectMembers, ProjectMembershipInitializer {
    private final ProjectMemberRepository members;
    private final ProjectAccess access;
    private final BoardRevision revisions;
    private final ProjectRoleRepository roles;
    private final HistoryWriter history;
    private final HistoryQueries historyQueries;
    private final CurrentActor actor;
    private final MemberAssignments assignments;
    private final PermissionService permissions;

    public ProjectMemberService(ProjectMemberRepository members, ProjectAccess access,
            ProjectRoleRepository roles, HistoryWriter history, PermissionService permissions,
            CurrentActor actor, MemberAssignments assignments, HistoryQueries historyQueries, BoardRevision revisions) {
        this.actor = actor;
        this.assignments = assignments;
        this.permissions = permissions;
        this.roles = roles;
        this.history = history;
        this.historyQueries = historyQueries;
        this.members = members;
        this.access = access;
        this.revisions = revisions;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void addCreator(UUID projectId, UUID userId) {
        var admin = roles.save(new ProjectRole(UUID.randomUUID(), projectId, "Администратор", true));
        roles.save(new ProjectRole(UUID.randomUUID(), projectId, "Участник", false));
        members.save(new ProjectMember(new ProjectMemberId(projectId, userId), admin.id()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HistoryResponse activity(UUID projectId, UUID userId, HistoryFilter filter) {
        access.require(projectId, ProjectAction.VIEW_MEMBER_ACTIVITY, PermissionScope.project(projectId));
        if (!areMembers(projectId, Set.of(userId))) {
            throw new ProjectOperationException(404, "MEMBER_NOT_FOUND", "Участник не найден");
        }
        return historyQueries.forMember(projectId, userId, filter);
    }

    @Transactional(readOnly = true)
    public List<MemberDetails> list(UUID projectId) {
        access.require(projectId, ProjectAction.VIEW_MEMBERS, PermissionScope.project(projectId));
        return members.listMembers(projectId).stream().map(row -> MemberDetails.from(row, row.role())).toList();
    }

    @Transactional
    public MemberDetails assignRole(UUID projectId, UUID userId, UUID roleId) {
        var context = access.lockForChange(projectId, ProjectAction.MANAGE_PROJECT_PERMISSIONS, PermissionScope.project(projectId));
        if (roleId == null) {
            throw new ProjectValidationException(List.of(new Violation("roleId", "REQUIRED", "Укажите роль")));
        }
        var role = roles.findByProjectIdAndId(projectId, roleId)
                .orElseThrow(() -> new ProjectOperationException(404, "ROLE_NOT_FOUND", "Роль не найдена"));
        var row = assignMembers(context, role, Set.of(userId)).getFirst();
        if (!row.role().id().equals(role.id())) {
            revisions.advanceBoardVersion(projectId);
        }
        return MemberDetails.from(row, role);
    }

    @Transactional
    public void remove(UUID projectId, UUID userId) {
        var action = userId.equals(actor.id()) ? ProjectAction.VIEW_MEMBERS : ProjectAction.REMOVE_MEMBER;
        var context = access.lockForChange(projectId, action, PermissionScope.project(projectId));
        var row = members.findMembers(projectId, Set.of(userId)).stream().findFirst()
                .orElseThrow(() -> new ProjectOperationException(404, "MEMBER_NOT_FOUND", "Участник не найден"));
        if (row.role().hasAllPermissions()) {
            if (!context.hasAllPermissions()) {
                throw new AccessDeniedException("Administrator required");
            }
            requireRemainingAdmin(projectId, 1);
        }
        assignments.unassignMember(projectId, userId);
        permissions.removeMemberRestrictions(projectId, userId);
        members.delete(row.member());
        revisions.advanceBoardVersion(projectId);
        history.record(EventType.MEMBER_REMOVED, projectId, userId, row.name(), null,
                List.of(history.change("roleId", row.role().id(), null),
                        history.change("roleName", row.role().name(), null)));
    }

    private void requireRemainingAdmin(UUID projectId, long removed) {
        if (removed >= members.countAdmins(projectId)) {
            throw new ProjectOperationException(409, "LAST_PROJECT_ADMIN", "В проекте должен остаться администратор");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void assignInitialRoles(ProjectRole role, List<UUID> userIds) {
        var context = access.require(role.projectId(), ProjectAction.MANAGE_PROJECT_PERMISSIONS, PermissionScope.project(role.projectId()));
        assignMembers(context, role, Set.copyOf(userIds));
    }

    private List<MemberWithRole> assignMembers(ProjectContext context, ProjectRole role, Set<UUID> userIds) {
        var projectId = role.projectId();
        var rows = members.findMembers(projectId, userIds);
        if (rows.size() != userIds.size()) {
            throw new ProjectOperationException(404, "MEMBER_NOT_FOUND", "Участник не найден");
        }
        long demotions = rows.stream().filter(row -> row.role().hasAllPermissions()).count();
        permissions.requireAssignment(context, role, demotions > 0);
        if (!role.hasAllPermissions() && demotions > 0) {
            requireRemainingAdmin(projectId, demotions);
        }
        for (var row : rows) {
            if (!row.role().id().equals(role.id())) {
                row.member().assignRole(role.id());
                history.record(EventType.MEMBER_ROLE_CHANGED, projectId, row.member().id().userId(), row.name(), null,
                        List.of(history.change("roleId", row.role().id(), role.id()),
                                history.change("roleName", row.role().name(), role.name())));
            }
        }
        return rows;
    }

    @Override
    public boolean areMembers(UUID projectId, Collection<UUID> userIds) {
        var ids = Set.copyOf(userIds);
        return ids.isEmpty() || members.countByIdProjectIdAndIdUserIdIn(projectId, ids) == ids.size();
    }
}
