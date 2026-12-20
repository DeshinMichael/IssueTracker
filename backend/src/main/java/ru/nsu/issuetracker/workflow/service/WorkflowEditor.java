package ru.nsu.issuetracker.workflow.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.history.model.FieldChange;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.api.WorkflowPermissions;
import ru.nsu.issuetracker.workflow.api.WorkflowBoard;
import ru.nsu.issuetracker.workflow.api.WorkflowException;
import ru.nsu.issuetracker.workflow.dto.WorkflowDetails;
import ru.nsu.issuetracker.workflow.dto.WorkflowInput;
import ru.nsu.issuetracker.workflow.dto.WorkflowOperation;
import ru.nsu.issuetracker.workflow.entity.Workflow;
import ru.nsu.issuetracker.workflow.repository.WorkflowRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Service
@Transactional
public class WorkflowEditor {
    private final WorkflowRepository workflows;
    private final WorkflowTransitionRepository transitions;
    private final WorkflowService reader;
    private final ProjectAccess access;
    private final BoardRevision revisions;
    private final WorkflowPermissions permissions;
    private final HistoryWriter history;
    private final ColumnEditor columns;
    private final TransitionEditor edges;

    WorkflowEditor(WorkflowRepository workflows, WorkflowTransitionRepository transitions,
            WorkflowService reader, ProjectAccess access, HistoryWriter history, ColumnEditor columns,
            TransitionEditor edges, BoardRevision revisions, WorkflowPermissions permissions) {
        this.permissions = permissions;
        this.edges = edges;
        this.workflows = workflows;
        this.transitions = transitions;
        this.reader = reader;
        this.access = access;
        this.revisions = revisions;
        this.history = history;
        this.columns = columns;
    }

    public WorkflowBoard.ColumnDetails saveColumn(UUID projectId, UUID id, WorkflowInput input) {
        var edit = begin(projectId);
        configure(projectId);
        var saved = columns.save(edit.workflow(), id, input);
        return finish(edit, saved).workflow().columns().stream().filter(c -> c.id().equals(saved)).findFirst().orElseThrow();
    }

    public WorkflowDetails start(UUID projectId, WorkflowInput input) {
        var edit = begin(projectId);
        configure(projectId);
        columns.start(edit.workflow(), input);
        return finish(edit, edit.workflow().startColumnId());
    }

    public WorkflowBoard.TransitionDetails saveTransition(UUID projectId, UUID id, WorkflowInput input) {
        var edit = begin(projectId);
        UUID saved;
        if (id == null) {
            saved = edges.create(edit.workflow(), input);
        } else {
            edges.update(edit.workflow(), id, input);
            saved = id;
        }
        return finish(edit, saved).workflow().transitions().stream().filter(t -> t.id().equals(saved)).findFirst().orElseThrow();
    }

    public void deleteTransition(UUID projectId, UUID id) {
        var edit = begin(projectId);
        edges.delete(edit.workflow(), id);
        finish(edit, id);
    }

    public void deleteColumn(UUID projectId, UUID id, UUID targetId) {
        var edit = begin(projectId);
        columns.delete(edit.workflow(), id, targetId, configure(projectId).hasAllPermissions());
        finish(edit, id);
    }

    public WorkflowDetails batch(UUID projectId, WorkflowInput input) {
        var edit = begin(projectId);
        input.fields("operations");
        var operations = input.data().path("operations");
        if (!operations.isArray() || operations.isEmpty()) {
            throw WorkflowException.invalid("operations", "REQUIRED");
        }
        var restrictions = permissions.transitionRestrictions(projectId);
        var references = new HashMap<String, UUID>();
        for (var node : operations) {
            apply(edit.workflow(), WorkflowOperation.parse(node, references), references);
        }
        var changes = new ArrayList<FieldChange>();
        if (!restrictions.isEmpty()) {
            var remaining = Set.copyOf(permissions.transitionRestrictions(projectId));
            var removed = restrictions.stream().filter(rule -> !remaining.contains(rule)).toList();
            if (!removed.isEmpty()) {
                changes.add(history.change("transitionRestrictions", removed, List.of()));
            }
        }
        return finish(edit, edit.workflow().id(), changes);
    }

    private void apply(Workflow workflow, WorkflowOperation operation, Map<String, UUID> references) {
        var input = operation.input();
        var project = workflow.projectId();
        switch (operation.type()) {
            case "CREATE_COLUMN" -> {
                configure(project);
                var created = columns.save(workflow, null, input);
                if (operation.ref() != null) {
                    references.put(operation.ref(), created);
                }
            }
            case "UPDATE_COLUMN" -> {
                configure(project);
                columns.save(workflow, input.id("columnId"), operation.without("columnId"));
            }
            case "DELETE_COLUMN" -> {
                input.fields("columnId", "targetColumnId");
                var target = input.data().has("targetColumnId") ? input.id("targetColumnId") : null;
                columns.delete(workflow, input.id("columnId"), target, configure(project).hasAllPermissions());
            }
            case "SET_START_COLUMN" -> {
                configure(project);
                columns.start(workflow, input);
            }
            case "CREATE_TRANSITION" -> edges.create(workflow, input);
            case "UPDATE_TRANSITION" -> edges.update(workflow, input.id("transitionId"), operation.without("transitionId"));
            case "DELETE_TRANSITION" -> {
                input.fields("transitionId");
                edges.delete(workflow, input.id("transitionId"));
            }
            case "CONFIGURE_RETURN" -> edges.configureReturns(workflow, input);
            default -> throw WorkflowException.invalid("type", "UNSUPPORTED_VALUE");
        }
    }

    private ProjectContext configure(UUID projectId) {
        return access.require(projectId, ProjectAction.CONFIGURE_WORKFLOW, PermissionScope.project(projectId));
    }

    private record Edit(Workflow workflow, String projectName, WorkflowBoard before) { }

    private Edit begin(UUID projectId) {
        var project = access.lockForChange(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        return new Edit(workflows.findByProjectId(projectId).orElseThrow(), project.projectName(), reader.board(projectId));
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
        var graph = new WorkflowGraph(transitions.findOrderedByWorkflowId(workflow.id()));
        if (!graph.validReturns()) {
            throw WorkflowException.invalidReturn();
        }
        var before = edit.before();
        var after = reader.board(workflow.projectId());
        if (!before.startColumnId().equals(after.startColumnId())) {
            columns.clearPreviousStart(workflow, before.startColumnId());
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
