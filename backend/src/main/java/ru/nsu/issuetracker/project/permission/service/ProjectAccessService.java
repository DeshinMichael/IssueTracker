package ru.nsu.issuetracker.project.permission.service;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.project.management.exception.ProjectNotFoundException;
import ru.nsu.issuetracker.project.management.repository.ProjectRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ProjectAccessService implements ProjectAccess {
    private final ProjectRepository projects;
    private final CurrentActor currentUser;

    public ProjectAccessService(ProjectRepository projects, CurrentActor currentUser) {
        this.projects = projects;
        this.currentUser = currentUser;
    }

    @Override
    public ProjectContext require(UUID projectId, ProjectAction action, PermissionScope scope) {
        var access = projects.findAccessibleProject(projectId, currentUser.id())
                .orElseThrow(ProjectNotFoundException::new);
        var expectedKind = switch (action) {
            case VIEW_TASK -> ScopeKind.TASK;
            case VIEW_BOARD, VIEW_ROLES, VIEW_MEMBERS, CREATE_TASK, MOVE_TASK, CREATE_ROLE,
                    MANAGE_PROJECT_PERMISSIONS -> ScopeKind.PROJECT;
        };
        boolean basicAccess = switch (action) {
            case VIEW_BOARD, VIEW_TASK, VIEW_ROLES, VIEW_MEMBERS -> true;
            default -> false;
        };
        if ((!basicAccess && !access.role().hasAllPermissions()) || !projectId.equals(scope.projectId())
                || scope.kind() != expectedKind || scope.resourceId() == null
                || (expectedKind == ScopeKind.PROJECT && !projectId.equals(scope.resourceId()))) {
            throw new AccessDeniedException("Action is not granted");
        }
        var project = access.project();
        return new ProjectContext(project.id(), project.name(), project.description(), project.createdAt(),
                access.role().id(), access.role().name(), access.role().hasAllPermissions());
    }

    @Override
    public ProjectContext lockForChange(UUID projectId, ProjectAction action, PermissionScope scope) {
        projects.lockAccessibleProject(projectId, currentUser.id()).orElseThrow(ProjectNotFoundException::new);
        return require(projectId, action, scope);
    }
}
