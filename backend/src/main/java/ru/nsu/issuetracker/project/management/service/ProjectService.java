package ru.nsu.issuetracker.project.management.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryQueries;
import ru.nsu.issuetracker.history.api.HistoryRequest;
import ru.nsu.issuetracker.history.api.HistoryResponse;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.project.api.InitialWorkflow;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.management.dto.CreateProjectRequest;
import ru.nsu.issuetracker.project.management.dto.ProjectList;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.project.management.dto.UpdateProjectRequest;
import ru.nsu.issuetracker.project.management.entity.Project;
import ru.nsu.issuetracker.project.management.exception.InvalidConfirmationException;
import ru.nsu.issuetracker.project.management.exception.ProjectValidationException;
import ru.nsu.issuetracker.project.management.repository.ProjectDeletionRepository;
import ru.nsu.issuetracker.project.management.repository.ProjectRepository;
import ru.nsu.issuetracker.project.membership.entity.ProjectMember;
import ru.nsu.issuetracker.project.membership.entity.ProjectMemberId;
import ru.nsu.issuetracker.project.membership.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;
import ru.nsu.issuetracker.project.role.repository.ProjectRoleRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.web.ApiError;

@Service
public class ProjectService {
    private final ProjectRepository projects;
    private final InitialWorkflow workflows;
    private final ProjectRoleRepository roles;
    private final ProjectMemberRepository members;
    private final CurrentActor currentUser;
    private final HistoryWriter history;
    private final HistoryQueries historyQueries;
    private final ProjectAccess access;
    private final ProjectDeletionRepository deletion;

    public ProjectService(ProjectRepository projects, InitialWorkflow workflows,
            ProjectRoleRepository roles, ProjectMemberRepository members, CurrentActor currentUser, HistoryWriter history,
            ProjectAccess access, ProjectDeletionRepository deletion, HistoryQueries historyQueries) {
        this.access = access;
        this.deletion = deletion;
        this.projects = projects;
        this.workflows = workflows;
        this.roles = roles;
        this.members = members;
        this.currentUser = currentUser;
        this.history = history;
        this.historyQueries = historyQueries;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public HistoryResponse history(UUID projectId, HistoryRequest request) {
        access.require(projectId, ProjectAction.VIEW_PROJECT_HISTORY, PermissionScope.project(projectId));
        return historyQueries.forProject(projectId, request.actorId(), request.filter());
    }

    @Transactional
    public ProjectSummary create(CreateProjectRequest request) {
        var input = request.normalized();
        var userId = currentUser.id();
        var project = projects.save(new Project(UUID.randomUUID(), input.name(), input.description(),
                Instant.now().truncatedTo(ChronoUnit.MICROS)));
        workflows.createForProject(project.id());
        var role = roles.save(new ProjectRole(UUID.randomUUID(), project.id(), "Администратор", true));
        roles.save(new ProjectRole(UUID.randomUUID(), project.id(), "Участник", false));
        members.save(new ProjectMember(new ProjectMemberId(project.id(), userId), role.id()));
        projects.flush();
        history.record(EventType.PROJECT_CREATED, project.id(), project.id(), project.name(), null, List.of(
                history.change("name", null, project.name()),
                history.change("description", null, project.description())));
        return ProjectSummary.from(project, role);
    }

    @Transactional
    public ProjectSummary update(UUID projectId, UpdateProjectRequest request) {
        var context = access.lockForChange(projectId, ProjectAction.UPDATE_PROJECT, PermissionScope.project(projectId));
        var input = request.normalized(context);
        var changes = new ArrayList<FieldChange>();
        if (!context.projectName().equals(input.name())) {
            changes.add(history.change("name", context.projectName(), input.name()));
        }
        if (!Objects.equals(context.description(), input.description())) {
            changes.add(history.change("description", context.description(), input.description()));
        }
        if (!changes.isEmpty()) {
            projects.getReferenceById(projectId).update(input.name(), input.description());
            projects.advanceBoardVersion(projectId);
            history.record(EventType.PROJECT_UPDATED, projectId, projectId, input.name(), null, changes);
        }
        return ProjectSummary.from(context, input.name(), input.description());
    }

    @Transactional
    public void delete(UUID projectId, String confirmationName) {
        var project = access.lockForChange(projectId, ProjectAction.DELETE_PROJECT, PermissionScope.project(projectId));
        if (confirmationName == null || confirmationName.isEmpty()) {
            throw new ProjectValidationException(List.of(new ApiError.FieldError(
                    "confirmationName", "REQUIRED", "Введите название проекта")));
        }
        if (!project.projectName().equals(confirmationName)) {
            throw new InvalidConfirmationException();
        }
        deletion.deleteContents(projectId);
        projects.deleteById(projectId);
    }

    @Transactional(readOnly = true)
    public ProjectList list() {
        return new ProjectList(projects.findAccessibleProjects(currentUser.id()).stream()
                .map(access -> ProjectSummary.from(access.project(), access.role()))
                .toList());
    }
}
