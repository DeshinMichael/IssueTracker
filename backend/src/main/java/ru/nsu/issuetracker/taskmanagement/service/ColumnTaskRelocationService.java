package ru.nsu.issuetracker.taskmanagement.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.taskmanagement.entity.Task;
import ru.nsu.issuetracker.taskmanagement.repository.TaskRepository;
import ru.nsu.issuetracker.workflow.api.ColumnTaskRelocation;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class ColumnTaskRelocationService implements ColumnTaskRelocation {
    private final TaskRepository tasks;
    private final HistoryWriter history;

    public ColumnTaskRelocationService(TaskRepository tasks, HistoryWriter history) {
        this.tasks = tasks;
        this.history = history;
    }

    @Override
    public boolean hasTasks(UUID projectId, UUID columnId) {
        return tasks.existsByProjectIdAndColumnId(projectId, columnId);
    }

    @Override
    public void relocate(UUID projectId, WorkflowColumn source, WorkflowColumn target) {
        int position = tasks.nextPosition(target.id());
        for (var task : tasks.findByProjectIdAndColumnIdOrderByPosition(projectId, source.id())) {
            move(projectId, task, source, target, position++);
        }
        tasks.flush();
    }

    void move(UUID projectId, Task task, WorkflowColumn source, WorkflowColumn target, int position) {
        task.moveTo(target.id(), position, task.nextUpdate());
        history.record(EventType.TASK_MOVED, projectId, task.id(), task.title(), task.id(), List.of(
                history.change("column", Map.of("id", source.id(), "name", source.name()),
                        Map.of("id", target.id(), "name", target.name()))));
    }
}
