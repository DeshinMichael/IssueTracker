package ru.nsu.issuetracker.project.role.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.role.dto.RoleDetails;
import ru.nsu.issuetracker.project.role.repository.ProjectRoleRepository;

@Service
public class ProjectRoleService {
    private final ProjectRoleRepository roles;
    private final ProjectAccess access;

    public ProjectRoleService(ProjectRoleRepository roles, ProjectAccess access) {
        this.roles = roles;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<RoleDetails> list(UUID projectId) {
        access.require(projectId, ProjectAction.VIEW_ROLES, PermissionScope.project(projectId));
        return roles.findByProjectIdOrderByName(projectId).stream().map(RoleDetails::from).toList();
    }
}
