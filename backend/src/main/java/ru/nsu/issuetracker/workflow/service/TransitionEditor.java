package ru.nsu.issuetracker.workflow.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.WorkflowPermissions;
import ru.nsu.issuetracker.workflow.api.WorkflowException;
import ru.nsu.issuetracker.workflow.dto.WorkflowInput;
import ru.nsu.issuetracker.workflow.entity.TransitionKind;
import ru.nsu.issuetracker.workflow.entity.Workflow;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Component
class TransitionEditor {
    private final WorkflowTransitionRepository transitions;
    private final ColumnEditor columns;
    private final ProjectAccess access;
    private final WorkflowPermissions permissions;

    TransitionEditor(WorkflowTransitionRepository transitions, ColumnEditor columns,
            ProjectAccess access, WorkflowPermissions permissions) {
        this.transitions = transitions;
        this.columns = columns;
        this.access = access;
        this.permissions = permissions;
    }

    UUID create(Workflow workflow, WorkflowInput input) {
        configure(workflow);
        input.fields("sourceId", "targetId", "kind", "allowedRoleIds");
        var source = columns.require(workflow, input.id("sourceId")).id();
        var target = columns.require(workflow, input.id("targetId")).id();
        if (source.equals(target)) {
            throw WorkflowException.invalid("targetId", "INVALID_FORMAT");
        }
        if (transitions.findTransition(workflow.projectId(), workflow.id(), source, target).isPresent()) {
            throw new WorkflowException(409, "TRANSITION_ALREADY_EXISTS", "Переход уже существует");
        }
        var kind = input.data().has("kind") ? input.kind() : TransitionKind.FORWARD;
        var edge = transitions.save(new WorkflowTransition(UUID.randomUUID(), workflow.id(), source, target, kind));
        if (input.data().hasNonNull("allowedRoleIds")) {
            var roles = input.allowedRoles();
            if (!roles.isEmpty()) {
                permissions.setAllowedRoles(scope(workflow, edge), roles);
            }
        }
        return edge.id();
    }

    void configureReturns(Workflow workflow, WorkflowInput input) {
        configure(workflow);
        input.fields("sourceId", "allowedRoleIds");
        var source = columns.require(workflow, input.id("sourceId")).id();
        var graph = new WorkflowGraph(transitions.findOrderedByWorkflowId(workflow.id()));
        var targets = graph.predecessors(source);
        if (targets.isEmpty()) {
            throw WorkflowException.invalidReturn();
        }
        var roles = input.data().hasNonNull("allowedRoleIds") ? input.allowedRoles() : null;
        for (var target : targets) {
            var edge = transitions.findTransition(workflow.projectId(), workflow.id(), source, target)
                    .orElseGet(() -> transitions.save(new WorkflowTransition(UUID.randomUUID(), workflow.id(),
                            source, target, TransitionKind.RETURN)));
            edge.changeKind(TransitionKind.RETURN);
            if (roles != null) {
                permissions.setAllowedRoles(scope(workflow, edge), roles);
            }
        }
    }

    void update(Workflow workflow, UUID id, WorkflowInput input) {
        input.fields("kind", "allowedRoleIds");
        var edge = require(workflow, id);
        if (input.data().has("kind")) {
            configure(workflow);
            edge.changeKind(input.kind());
        }
        if (input.data().has("allowedRoleIds")) {
            permissions.setAllowedRoles(scope(workflow, edge), input.allowedRoles());
        }
    }

    void delete(Workflow workflow, UUID id) {
        configure(workflow);
        var edge = require(workflow, id);
        permissions.removeScope(scope(workflow, edge));
        transitions.delete(edge);
        transitions.flush();
    }

    private WorkflowTransition require(Workflow workflow, UUID id) {
        return transitions.findByIdAndWorkflowId(id, workflow.id())
                .orElseThrow(() -> new WorkflowException(404, "TRANSITION_NOT_FOUND", "Переход не найден"));
    }

    private PermissionScope scope(Workflow workflow, WorkflowTransition edge) {
        return PermissionScope.transition(workflow.projectId(), edge.id(), edge.sourceId());
    }

    private void configure(Workflow workflow) {
        access.require(workflow.projectId(), ProjectAction.CONFIGURE_WORKFLOW, PermissionScope.project(workflow.projectId()));
    }
}
