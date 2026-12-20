package ru.nsu.issuetracker.project.permission.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import ru.nsu.issuetracker.project.permission.entity.PermissionMatrix;
import ru.nsu.issuetracker.project.permission.repository.PermissionRuleRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ProjectAccessService implements ProjectAccess {
    private final ProjectRepository projects;
    private final CurrentActor currentUser;
    private final PermissionRuleRepository rules;

    public ProjectAccessService(ProjectRepository projects, CurrentActor currentUser, PermissionRuleRepository rules) {
        this.rules = rules;
        this.projects = projects;
        this.currentUser = currentUser;
    }

    @Override
    public Map<UUID, List<UUID>> allowedRoles(UUID projectId, List<PermissionScope> transitions) {
        var matrices = new HashMap<UUID, PermissionMatrix>();
        rules.findByProject(projectId).forEach((id, grants) -> matrices.put(id, new PermissionMatrix(grants)));
        var result = new HashMap<UUID, List<UUID>>();
        for (var edge : transitions) {
            var roles = matrices.entrySet().stream()
                    .filter(entry -> entry.getValue().includes(ProjectAction.MOVE_TASK, edge))
                    .map(Map.Entry::getKey).sorted().toList();
            result.put(edge.resourceId(), roles);
        }
        return result;
    }

    @Override
    public ProjectContext require(UUID projectId, ProjectAction action, PermissionScope scope) {
        var access = projects.findAccessibleProject(projectId, currentUser.id())
                .orElseThrow(ProjectNotFoundException::new);
        boolean basicAccess = switch (action) {
            case VIEW_BOARD, VIEW_TASK, VIEW_ROLES, VIEW_MEMBERS -> true;
            default -> false;
        };
        if (!projectId.equals(scope.projectId()) || scope.kind() == null || !action.supports(scope.kind())
                || scope.resourceId() == null
                || (scope.kind() == ScopeKind.PROJECT && !projectId.equals(scope.resourceId()))) {
            throw new AccessDeniedException("Invalid scope");
        }
        if (!basicAccess && !access.role().hasAllPermissions()
                && (action == ProjectAction.DELETE_PROJECT || !new PermissionMatrix(rules.findByRole(access.role().id()))
                        .allows(action, scope, currentUser.id()))) {
            throw new AccessDeniedException("Action is not granted");
        }
        var project = access.project();
        return new ProjectContext(project.id(), project.name(), project.description(), project.createdAt(),
                access.role().id(), access.role().name(), access.role().hasAllPermissions(), project.boardVersion());
    }

    @Override
    public ProjectContext lockForChange(UUID projectId, ProjectAction action, PermissionScope scope) {
        projects.lockAccessibleProject(projectId, currentUser.id()).orElseThrow(ProjectNotFoundException::new);
        return require(projectId, action, scope);
    }
}
