package ru.nsu.issuetracker.workflow.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.WorkflowPermissions;
import ru.nsu.issuetracker.workflow.api.ColumnTaskRelocation;
import ru.nsu.issuetracker.workflow.api.WorkflowException;
import ru.nsu.issuetracker.workflow.dto.WorkflowInput;
import ru.nsu.issuetracker.workflow.entity.Workflow;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;
import ru.nsu.issuetracker.workflow.repository.WorkflowColumnRepository;
import ru.nsu.issuetracker.workflow.repository.WorkflowTransitionRepository;

@Component
class ColumnEditor {
    private final WorkflowColumnRepository columns;

    private final WorkflowTransitionRepository transitions;
    private final ColumnTaskRelocation tasks;
    private final WorkflowPermissions permissions;

    ColumnEditor(WorkflowColumnRepository columns, WorkflowTransitionRepository transitions,
            ColumnTaskRelocation tasks, WorkflowPermissions permissions) {
        this.transitions = transitions;
        this.tasks = tasks;
        this.permissions = permissions;
        this.columns = columns;
    }

    WorkflowColumn require(Workflow workflow, UUID id) {
        return columns.findByIdAndWorkflowId(id, workflow.id())
                .orElseThrow(() -> new WorkflowException(404, "COLUMN_NOT_FOUND", "Колонка не найдена"));
    }

    UUID save(Workflow workflow, UUID id, WorkflowInput input) {
        input.fields("name", "position");
        var ordered = new ArrayList<>(columns.findByWorkflowIdOrderByPositionAsc(workflow.id()));
        var current = id == null ? null : require(workflow, id);
        if (current != null) {
            ordered.remove(current);
        }
        var name = current == null || input.data().has("name") ? input.name() : current.name();
        if (ordered.stream().anyMatch(column -> name.equalsIgnoreCase(column.name()))) {
            throw new WorkflowException(409, "COLUMN_NAME_ALREADY_EXISTS", "Название колонки уже занято");
        }
        int position = input.position(current == null ? ordered.size() : current.position(), ordered.size());
        if (current == null) {
            current = columns.save(new WorkflowColumn(UUID.randomUUID(), workflow.id(), name, position));
        } else {
            current.rename(name);
        }
        ordered.add(position, current);
        renumber(ordered);
        return current.id();
    }

    void start(Workflow workflow, WorkflowInput input) {
        input.fields("startColumnId");
        workflow.startAt(require(workflow, input.id("startColumnId")).id());
    }

    private void renumber(List<WorkflowColumn> ordered) {
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).moveTo(i);
        }
    }

    void delete(Workflow workflow, UUID id, UUID targetId, boolean administrator) {
        var source = require(workflow, id);
        var ordered = new ArrayList<>(columns.findByWorkflowIdOrderByPositionAsc(workflow.id()));
        if (ordered.size() == 1 || workflow.startColumnId().equals(id)) {
            throw new WorkflowException(422, "WORKFLOW_CONSTRAINT_VIOLATION", "Нельзя удалить стартовую колонку");
        }
        var project = workflow.projectId();
        if (targetId != null) {
            if (!administrator) {
                throw new AccessDeniedException("Only administrators can migrate tasks");
            }
            if (id.equals(targetId)) {
                throw WorkflowException.invalid("targetColumnId", "INVALID_FORMAT");
            }
            tasks.relocate(project, source, require(workflow, targetId));
        } else if (tasks.hasTasks(project, id)) {
            throw new WorkflowException(409, "COLUMN_NOT_EMPTY", "В колонке остались задачи");
        }
        for (var edge : transitions.findOrderedByWorkflowId(workflow.id())) {
            if (edge.sourceId().equals(id) || edge.targetId().equals(id)) {
                permissions.removeScope(PermissionScope.transition(project, edge.id(), edge.sourceId()));
                transitions.delete(edge);
            }
        }
        transitions.flush();
        permissions.removeScope(PermissionScope.column(project, id));
        ordered.remove(source);
        columns.delete(source);
        renumber(ordered);
        columns.flush();
    }

    void clearPreviousStart(Workflow workflow, UUID previousStart) {
        permissions.removeCreationRules(workflow.projectId(), previousStart);
    }
}
