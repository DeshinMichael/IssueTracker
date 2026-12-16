package ru.nsu.issuetracker.project.role.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.management.exception.ProjectRoleException;
import ru.nsu.issuetracker.project.membership.service.ProjectMemberService;
import ru.nsu.issuetracker.project.role.dto.CreateRoleRequest;
import ru.nsu.issuetracker.project.role.dto.RoleDetails;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;
import ru.nsu.issuetracker.project.role.repository.ProjectRoleRepository;

@Service
public class ProjectRoleService {
    private final ProjectRoleRepository roles;
    private final ProjectAccess access;
    private final ProjectMemberService members;
    private final HistoryWriter history;

    public ProjectRoleService(ProjectRoleRepository roles, ProjectAccess access, ProjectMemberService members,
            HistoryWriter history) {
        this.members = members;
        this.history = history;
        this.roles = roles;
        this.access = access;
    }

    @Transactional
    public RoleDetails create(UUID projectId, CreateRoleRequest request) {
        access.lockForChange(projectId, ProjectAction.CREATE_ROLE, PermissionScope.project(projectId));
        var input = request.normalized();
        if (roles.nameExists(projectId, input.name())) {
            throw new ProjectRoleException(409, "ROLE_NAME_ALREADY_EXISTS", "Роль с таким названием уже существует");
        }
        var role = roles.save(new ProjectRole(UUID.randomUUID(), projectId, input.name(), input.description(),
                false, false));
        history.record(EventType.ROLE_CREATED, projectId, role.id(), role.name(), null,
                List.of(history.change("name", null, role.name()), history.change("description", null, role.description())));
        if (!input.userIds().isEmpty()) {
            members.assignInitialRoles(role, input.userIds());
        }
        return RoleDetails.from(role);
    }

    @Transactional(readOnly = true)
    public List<RoleDetails> list(UUID projectId) {
        access.require(projectId, ProjectAction.VIEW_ROLES, PermissionScope.project(projectId));
        return roles.findByProjectIdOrderByName(projectId).stream().map(RoleDetails::from).toList();
    }
}
