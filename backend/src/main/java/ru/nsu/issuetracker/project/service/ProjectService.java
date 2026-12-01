package ru.nsu.issuetracker.project.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.dto.CreateProjectRequest;
import ru.nsu.issuetracker.project.dto.ProjectBoard;
import ru.nsu.issuetracker.project.dto.ProjectList;
import ru.nsu.issuetracker.project.dto.ProjectSummary;
import ru.nsu.issuetracker.project.entity.Project;
import ru.nsu.issuetracker.project.entity.ProjectMember;
import ru.nsu.issuetracker.project.entity.ProjectMemberId;
import ru.nsu.issuetracker.project.entity.ProjectRole;
import ru.nsu.issuetracker.project.exception.ProjectNotFoundException;
import ru.nsu.issuetracker.project.repository.ProjectMemberRepository;
import ru.nsu.issuetracker.project.repository.ProjectRepository;
import ru.nsu.issuetracker.project.repository.ProjectRoleRepository;
import ru.nsu.issuetracker.security.CurrentUser;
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
    private final CurrentUser currentUser;

    public ProjectService(ProjectRepository projects, WorkflowRepository workflows,
            WorkflowColumnRepository columns, WorkflowTransitionRepository transitions,
            ProjectRoleRepository roles, ProjectMemberRepository members, CurrentUser currentUser) {
        this.projects = projects;
        this.workflows = workflows;
        this.columns = columns;
        this.transitions = transitions;
        this.roles = roles;
        this.members = members;
        this.currentUser = currentUser;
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
        return ProjectSummary.from(project, role);
    }

    @Transactional(readOnly = true)
    public ProjectList list() {
        return new ProjectList(projects.findAccessibleProjects(currentUser.id()).stream()
                .map(access -> ProjectSummary.from(access.project(), access.role()))
                .toList());
    }

    @Transactional(readOnly = true)
    public ProjectBoard board(UUID projectId) {
        var access = projects.findAccessibleProject(projectId, currentUser.id())
                .orElseThrow(ProjectNotFoundException::new);
        if (!access.role().hasAllPermissions()) {
            throw new AccessDeniedException("VIEW_BOARD is not granted");
        }
        var workflow = workflows.findByProjectId(projectId)
                .orElseThrow(() -> new IllegalStateException("Project has no workflow"));
        var boardColumns = columns.findByWorkflowIdOrderByPositionAsc(workflow.id()).stream()
                .map(column -> new ProjectBoard.ColumnDetails(column.id(), column.name(), column.position()))
                .toList();
        var boardTransitions = transitions.findOrderedByWorkflowId(workflow.id()).stream()
                .map(transition -> new ProjectBoard.TransitionDetails(transition.id(), transition.sourceId(),
                        transition.targetId(), transition.kind()))
                .toList();
        return new ProjectBoard(ProjectSummary.from(access.project(), access.role()),
                new ProjectBoard.WorkflowDetails(workflow.id(), workflow.startColumnId(), boardColumns, boardTransitions),
                List.of());
    }
}
