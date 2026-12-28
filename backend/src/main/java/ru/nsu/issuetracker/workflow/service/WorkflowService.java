package ru.nsu.issuetracker.workflow.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.InitialWorkflow;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.WorkflowScopes;
import ru.nsu.issuetracker.workflow.api.TransitionNotAllowedException;
import ru.nsu.issuetracker.workflow.api.WorkflowBoard;
import ru.nsu.issuetracker.workflow.api.WorkflowQueries;
import ru.nsu.issuetracker.workflow.dto.WorkflowDetails;
import ru.nsu.issuetracker.workflow.entity.TransitionKind;
import ru.nsu.issuetracker.workflow.entity.Workflow;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;
import ru.nsu.issuetracker.workflow.repository.WorkflowColumnRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class WorkflowService implements InitialWorkflow, WorkflowQueries, WorkflowScopes {
    private final WorkflowRepository workflows;
    private final WorkflowColumnRepository columns;
    private final WorkflowTransitionRepository transitions;
    private final ProjectAccess access;

    public WorkflowService(WorkflowRepository workflows, WorkflowColumnRepository columns,
            WorkflowTransitionRepository transitions, ProjectAccess access) {
        this.access = access;
        this.workflows = workflows;
        this.columns = columns;
        this.transitions = transitions;
    }

    @Override
    public void createForProject(UUID projectId) {
        var workflowId = UUID.randomUUID();
        var start = new WorkflowColumn(UUID.randomUUID(), workflowId, "Запланировано", 0);
        var progress = new WorkflowColumn(UUID.randomUUID(), workflowId, "В работе", 1);
        var done = new WorkflowColumn(UUID.randomUUID(), workflowId, "Завершено", 2);
        workflows.save(new Workflow(workflowId, projectId, start.id()));
        columns.saveAll(List.of(start, progress, done));
        transitions.saveAll(List.of(
                new WorkflowTransition(UUID.randomUUID(), workflowId, start.id(), progress.id(), TransitionKind.FORWARD),
                new WorkflowTransition(UUID.randomUUID(), workflowId, progress.id(), done.id(), TransitionKind.FORWARD)));
    }

    @Transactional(readOnly = true)
    public WorkflowDetails details(UUID projectId) {
        access.require(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        return new WorkflowDetails(projectId, board(projectId));
    }

    @Override
    public WorkflowBoard board(UUID projectId) {
        var workflow = workflows.findByProjectId(projectId).orElseThrow();
        var boardColumns = columns.findByWorkflowIdOrderByPositionAsc(workflow.id()).stream()
                .map(column -> new WorkflowBoard.ColumnDetails(column.id(), column.name(), column.position())).toList();
        var edges = transitions.findOrderedByWorkflowId(workflow.id());
        var allowed = access.allowedRoles(projectId, edges.stream()
                .map(edge -> PermissionScope.transition(projectId, edge.id(), edge.sourceId())).toList());
        var boardTransitions = edges.stream()
                .map(transition -> new WorkflowBoard.TransitionDetails(transition.id(), transition.sourceId(),
                        transition.targetId(), transition.kind().apiName(), allowed.get(transition.id()))).toList();
        return new WorkflowBoard(workflow.id(), workflow.startColumnId(), boardColumns, boardTransitions);
    }

    @Override
    public WorkflowColumn initialColumn(UUID projectId) {
        var workflow = workflows.findByProjectId(projectId).orElseThrow();
        return column(workflow.id(), workflow.startColumnId()).orElseThrow();
    }

    @Override
    public Optional<WorkflowColumn> column(UUID workflowId, UUID columnId) {
        return columns.findByIdAndWorkflowId(columnId, workflowId);
    }

    @Override
    public boolean isInitialColumn(UUID projectId, UUID columnId) {
        return workflows.findByProjectId(projectId).map(w -> columnId.equals(w.startColumnId())).orElse(false);
    }

    @Override
    public boolean containsColumn(UUID projectId, UUID columnId) {
        return workflows.findByProjectId(projectId).flatMap(workflow -> column(workflow.id(), columnId)).isPresent();
    }

    @Override
    public Optional<UUID> transitionSource(UUID projectId, UUID transitionId) {
        return workflows.findByProjectId(projectId)
                .flatMap(workflow -> transitions.findByIdAndWorkflowId(transitionId, workflow.id()))
                .map(WorkflowTransition::sourceId);
    }

    @Override
    public WorkflowTransition requireTransition(UUID projectId, UUID workflowId, UUID sourceId, UUID targetId) {
        if (sourceId.equals(targetId)) {
            throw new TransitionNotAllowedException();
        }
        return transitions.findTransition(projectId, workflowId, sourceId, targetId)
                .orElseThrow(TransitionNotAllowedException::new);
    }
}
