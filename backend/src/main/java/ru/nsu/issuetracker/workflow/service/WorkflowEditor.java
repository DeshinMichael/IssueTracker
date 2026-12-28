package ru.nsu.issuetracker.workflow.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.api.WorkflowPermissions.TransitionRestriction;
import ru.nsu.issuetracker.project.api.WorkflowPermissions;
import ru.nsu.issuetracker.workflow.api.WorkflowException;
import ru.nsu.issuetracker.workflow.dto.WorkflowInput;
import ru.nsu.issuetracker.workflow.dto.WorkflowOperation;
import ru.nsu.issuetracker.workflow.entity.Workflow;

@Component
class WorkflowEditor {
    private final ProjectAccess access;
    private final WorkflowPermissions permissions;
    private final ColumnEditor columns;
    private final TransitionEditor edges;

    WorkflowEditor(ProjectAccess access, WorkflowPermissions permissions, ColumnEditor columns, TransitionEditor edges) {
        this.access = access;
        this.permissions = permissions;
        this.columns = columns;
        this.edges = edges;
    }

    UUID updateColumns(Workflow workflow, UUID id, WorkflowInput input) {
        configure(workflow.projectId());
        return columns.save(workflow, id, input);
    }

    void start(Workflow workflow, WorkflowInput input) {
        configure(workflow.projectId());
        columns.start(workflow, input);
    }

    void deleteColumn(Workflow workflow, UUID id, UUID targetId) {
        columns.delete(workflow, id, targetId, configure(workflow.projectId()).hasAllPermissions());
    }

    void clearPreviousStart(Workflow workflow, UUID previousStart) {
        columns.clearPreviousStart(workflow, previousStart);
    }

    UUID defineTransition(Workflow workflow, UUID id, WorkflowInput input) {
        if (id == null) {
            return edges.create(workflow, input);
        }
        edges.update(workflow, id, input);
        return id;
    }

    void deleteTransition(Workflow workflow, UUID id) {
        edges.delete(workflow, id);
    }

    List<TransitionRestriction> batch(Workflow workflow, WorkflowInput input) {
        var projectId = workflow.projectId();
        input.fields("operations");
        var operations = input.data().path("operations");
        if (!operations.isArray() || operations.isEmpty()) {
            throw WorkflowException.invalid("operations", "REQUIRED");
        }
        var restrictions = permissions.transitionRestrictions(projectId);
        var references = new HashMap<String, UUID>();
        for (var node : operations) {
            apply(workflow, WorkflowOperation.parse(node, references), references);
        }
        if (restrictions.isEmpty()) {
            return List.of();
        }
        var remaining = Set.copyOf(permissions.transitionRestrictions(projectId));
        return restrictions.stream().filter(rule -> !remaining.contains(rule)).toList();
    }

    private void apply(Workflow workflow, WorkflowOperation operation, Map<String, UUID> references) {
        var input = operation.input();
        switch (operation.type()) {
            case "CREATE_COLUMN" -> {
                var created = updateColumns(workflow, null, input);
                if (operation.ref() != null) {
                    references.put(operation.ref(), created);
                }
            }
            case "UPDATE_COLUMN" -> updateColumns(workflow, input.id("columnId"), operation.without("columnId"));
            case "DELETE_COLUMN" -> {
                input.fields("columnId", "targetColumnId");
                var target = input.data().has("targetColumnId") ? input.id("targetColumnId") : null;
                deleteColumn(workflow, input.id("columnId"), target);
            }
            case "SET_START_COLUMN" -> start(workflow, input);
            case "CREATE_TRANSITION" -> defineTransition(workflow, null, input);
            case "UPDATE_TRANSITION" ->
                    defineTransition(workflow, input.id("transitionId"), operation.without("transitionId"));
            case "DELETE_TRANSITION" -> {
                input.fields("transitionId");
                deleteTransition(workflow, input.id("transitionId"));
            }
            case "CONFIGURE_RETURN" -> edges.configureReturns(workflow, input);
            default -> throw WorkflowException.invalid("type", "UNSUPPORTED_VALUE");
        }
    }

    private ProjectContext configure(UUID projectId) {
        return access.require(projectId, ProjectAction.CONFIGURE_WORKFLOW, PermissionScope.project(projectId));
    }
}
