package ru.nsu.issuetracker.workflow.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ru.nsu.issuetracker.workflow.api.WorkflowException;
import ru.nsu.issuetracker.workflow.dto.WorkflowInput;
import ru.nsu.issuetracker.workflow.entity.Workflow;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;
import ru.nsu.issuetracker.workflow.repository.WorkflowColumnRepository;

@Component
class ColumnEditor {
    private final WorkflowColumnRepository columns;

    ColumnEditor(WorkflowColumnRepository columns) {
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
}
