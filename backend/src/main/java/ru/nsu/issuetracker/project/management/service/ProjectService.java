package ru.nsu.issuetracker.project.management.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.recording.service.HistoryService;
import ru.nsu.issuetracker.project.management.dto.CreateProjectRequest;
import ru.nsu.issuetracker.project.management.dto.ProjectList;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.project.management.entity.Project;
import ru.nsu.issuetracker.project.membership.entity.ProjectMember;
import ru.nsu.issuetracker.project.membership.entity.ProjectMemberId;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;
import ru.nsu.issuetracker.project.membership.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.project.management.repository.ProjectRepository;
import ru.nsu.issuetracker.project.role.repository.ProjectRoleRepository;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.workflow.entity.Workflow;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;
import ru.nsu.issuetracker.workflow.repository.WorkflowColumnRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Service
public class ProjectService {
    private final ProjectRepository projects;
    private final WorkflowRepository workflows;
    private final WorkflowColumnRepository columns;
    private final WorkflowTransitionRepository transitions;
    private final ProjectRoleRepository roles;
    private final ProjectMemberRepository members;
    private final CurrentActor currentUser;
    private final HistoryService history;

    public ProjectService(ProjectRepository projects, WorkflowRepository workflows,
            WorkflowColumnRepository columns, WorkflowTransitionRepository transitions,
            ProjectRoleRepository roles, ProjectMemberRepository members, CurrentActor currentUser, HistoryService history) {
        this.projects = projects;
        this.workflows = workflows;
        this.columns = columns;
        this.transitions = transitions;
        this.roles = roles;
        this.members = members;
        this.currentUser = currentUser;
        this.history = history;
    }

    @Transactional
    public ProjectSummary create(CreateProjectRequest request) {
        var input = request.normalized();
        var userId = currentUser.id();
        var project = projects.save(new Project(UUID.randomUUID(), input.name(), input.description(),
                "BASIC", Instant.now().truncatedTo(ChronoUnit.MICROS)));
        var workflowId = UUID.randomUUID();
        var start = new WorkflowColumn(UUID.randomUUID(), workflowId, "Запланировано", 0);
        var progress = new WorkflowColumn(UUID.randomUUID(), workflowId, "В работе", 1);
        var done = new WorkflowColumn(UUID.randomUUID(), workflowId, "Завершено", 2);
        workflows.save(new Workflow(workflowId, project.id(), start.id()));
        columns.saveAll(List.of(start, progress, done));
        transitions.saveAll(List.of(
                new WorkflowTransition(UUID.randomUUID(), workflowId, start.id(), progress.id(), "FORWARD"),
                new WorkflowTransition(UUID.randomUUID(), workflowId, progress.id(), done.id(), "FORWARD")));
        var role = roles.save(new ProjectRole(UUID.randomUUID(), project.id(), "Создатель", true));
        members.save(new ProjectMember(new ProjectMemberId(project.id(), userId), role.id()));
        projects.flush();
        history.record(EventType.PROJECT_CREATED, project.id(), project.id(), project.name(), null, List.of(
                history.change("name", null, project.name()),
                history.change("description", null, project.description())));
        return ProjectSummary.from(project, role);
    }

    @Transactional(readOnly = true)
    public ProjectList list() {
        return new ProjectList(projects.findAccessibleProjects(currentUser.id()).stream()
                .map(access -> ProjectSummary.from(access.project(), access.role()))
                .toList());
    }
}
