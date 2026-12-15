package ru.nsu.issuetracker.project.permission.service;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.management.exception.ProjectNotFoundException;
import ru.nsu.issuetracker.project.management.repository.ProjectAccess;
import ru.nsu.issuetracker.project.management.repository.ProjectRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ProjectAccessService {
    private final ProjectRepository projects;
    private final CurrentActor currentUser;

    public ProjectAccessService(ProjectRepository projects, CurrentActor currentUser) {
        this.projects = projects;
        this.currentUser = currentUser;
    }

    public ProjectAccess requireFullAccess(UUID projectId) {
        var access = projects.findAccessibleProject(projectId, currentUser.id())
                .orElseThrow(ProjectNotFoundException::new);
        if (!access.role().hasAllPermissions()) {
            throw new AccessDeniedException("Action is not granted");
        }
        return access;
    }

    public ProjectAccess lockForChange(UUID projectId) {
        projects.lockAccessibleProject(projectId, currentUser.id()).orElseThrow(ProjectNotFoundException::new);
        return requireFullAccess(projectId);
    }
}
