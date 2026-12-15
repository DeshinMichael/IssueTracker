package ru.nsu.issuetracker.task.board.service;

import java.util.UUID;
import ru.nsu.issuetracker.task.management.service.TaskReadService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.task.board.dto.ProjectBoard;
import ru.nsu.issuetracker.workflow.repository.WorkflowColumnRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Service
public class TaskBoardService {
    private final ProjectAccess access;
    private final WorkflowRepository workflows;
    private final WorkflowColumnRepository columns;
    private final WorkflowTransitionRepository transitions;
    private final TaskReadService tasks;

    public TaskBoardService(ProjectAccess access, WorkflowRepository workflows, WorkflowColumnRepository columns,
            WorkflowTransitionRepository transitions, TaskReadService tasks) {
        this.access = access;
        this.workflows = workflows;
        this.columns = columns;
        this.transitions = transitions;
        this.tasks = tasks;
    }

    @Transactional(readOnly = true)
    public ProjectBoard board(UUID projectId) {
        var context = access.require(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        var workflow = workflows.findByProjectId(projectId).orElseThrow();
        var boardColumns = columns.findByWorkflowIdOrderByPositionAsc(workflow.id()).stream()
                .map(column -> new ProjectBoard.ColumnDetails(column.id(), column.name(), column.position())).toList();
        var boardTransitions = transitions.findOrderedByWorkflowId(workflow.id()).stream()
                .map(transition -> new ProjectBoard.TransitionDetails(transition.id(), transition.sourceId(),
                        transition.targetId(), transition.kind())).toList();
        return new ProjectBoard(ProjectSummary.from(context),
                new ProjectBoard.WorkflowDetails(workflow.id(), workflow.startColumnId(), boardColumns, boardTransitions),
                tasks.cards(projectId));
    }
}
