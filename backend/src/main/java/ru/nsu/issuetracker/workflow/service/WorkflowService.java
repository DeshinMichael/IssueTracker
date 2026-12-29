package ru.nsu.issuetracker.workflow.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.api.InitialWorkflow;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.workflow.api.TransitionNotAllowedException;
import ru.nsu.issuetracker.workflow.api.WorkflowBoard;
import ru.nsu.issuetracker.workflow.api.WorkflowQueries;
import ru.nsu.issuetracker.workflow.dto.WorkflowDetails;
import ru.nsu.issuetracker.workflow.dto.WorkflowInput;
import ru.nsu.issuetracker.workflow.entity.TransitionKind;
import ru.nsu.issuetracker.workflow.entity.Workflow;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;
import ru.nsu.issuetracker.workflow.repository.WorkflowColumnRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class WorkflowService implements InitialWorkflow, WorkflowQueries {
    private final WorkflowRepository workflows;
    private final WorkflowColumnRepository columns;
    private final WorkflowTransitionRepository transitions;
    private final ProjectAccess access;
    private final WorkflowEditor editor;
    private final HistoryWriter history;
    private final BoardRevision revisions;

    WorkflowService(WorkflowRepository workflows, WorkflowColumnRepository columns,
            WorkflowTransitionRepository transitions, ProjectAccess access, WorkflowEditor editor,
            HistoryWriter history, BoardRevision revisions) {
        this.access = access;
        this.workflows = workflows;
        this.columns = columns;
        this.transitions = transitions;
        this.editor = editor;
        this.history = history;
        this.revisions = revisions;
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
    public WorkflowTransition requireTransition(UUID projectId, UUID workflowId, UUID sourceId, UUID targetId) {
        if (sourceId.equals(targetId)) {
            throw new TransitionNotAllowedException();
        }
        return transitions.findTransition(projectId, workflowId, sourceId, targetId)
                .orElseThrow(TransitionNotAllowedException::new);
    }

    @Transactional
    public WorkflowBoard.ColumnDetails updateColumns(UUID projectId, UUID id, WorkflowInput input) {
        var edit = begin(projectId);
        var saved = editor.updateColumns(edit.workflow(), id, input);
        return finish(edit, saved).workflow().columns().stream()
                .filter(c -> c.id().equals(saved)).findFirst().orElseThrow();
    }

    @Transactional
    public WorkflowDetails start(UUID projectId, WorkflowInput input) {
        var edit = begin(projectId);
        editor.start(edit.workflow(), input);
        return finish(edit, edit.workflow().startColumnId());
    }

    @Transactional
    public WorkflowBoard.TransitionDetails defineTransition(UUID projectId, UUID id, WorkflowInput input) {
        var edit = begin(projectId);
        var saved = editor.defineTransition(edit.workflow(), id, input);
        return finish(edit, saved).workflow().transitions().stream()
                .filter(t -> t.id().equals(saved)).findFirst().orElseThrow();
    }

    @Transactional
    public void deleteTransition(UUID projectId, UUID id) {
        var edit = begin(projectId);
        editor.deleteTransition(edit.workflow(), id);
        finish(edit, id);
    }

    @Transactional
    public void deleteColumn(UUID projectId, UUID id, UUID targetId) {
        var edit = begin(projectId);
        editor.deleteColumn(edit.workflow(), id, targetId);
        finish(edit, id);
    }

    @Transactional
    public WorkflowDetails batch(UUID projectId, WorkflowInput input) {
        var edit = begin(projectId);
        var removed = editor.batch(edit.workflow(), input);
        var changes = new ArrayList<FieldChange>();
        if (!removed.isEmpty()) {
            changes.add(history.change("transitionRestrictions", removed, List.of()));
        }
        return finish(edit, edit.workflow().id(), changes);
    }

    private record Edit(Workflow workflow, String projectName, WorkflowBoard before) { }

    private Edit begin(UUID projectId) {
        var project = access.lockForChange(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        return new Edit(workflows.findByProjectId(projectId).orElseThrow(), project.projectName(), board(projectId));
    }

    private String objectName(WorkflowBoard board, UUID id) {
        for (var column : board.columns()) {
            if (column.id().equals(id)) {
                return column.name();
            }
        }
        for (var edge : board.transitions()) {
            if (edge.id().equals(id)) {
                return columnName(board, edge.sourceId()) + " -> " + columnName(board, edge.targetId());
            }
        }
        return null;
    }

    private String columnName(WorkflowBoard board, UUID id) {
        return board.columns().stream().filter(column -> column.id().equals(id)).findFirst().orElseThrow().name();
    }

    private WorkflowDetails finish(Edit edit, UUID objectId) {
        return finish(edit, objectId, new ArrayList<>());
    }

    private WorkflowDetails finish(Edit edit, UUID objectId, List<FieldChange> changes) {
        var workflow = edit.workflow();
        new WorkflowGraphRules(transitions.findOrderedByWorkflowId(workflow.id())).validate();
        var before = edit.before();
        var after = board(workflow.projectId());
        if (!before.startColumnId().equals(after.startColumnId())) {
            editor.clearPreviousStart(workflow, before.startColumnId());
            changes.add(history.change("startColumnId", before.startColumnId(), after.startColumnId()));
        }
        if (!before.columns().equals(after.columns())) {
            changes.add(history.change("columns", before.columns(), after.columns()));
        }
        if (!before.transitions().equals(after.transitions())) {
            changes.add(history.change("transitions", before.transitions(), after.transitions()));
        }
        if (!changes.isEmpty()) {
            var name = objectId.equals(workflow.id()) ? edit.projectName() : objectName(after, objectId);
            revisions.advanceBoardVersion(workflow.projectId());
            history.record(EventType.WORKFLOW_UPDATED, workflow.projectId(), objectId,
                    name == null ? objectName(before, objectId) : name, null, changes);
        }
        return new WorkflowDetails(workflow.projectId(), after);
    }
}
