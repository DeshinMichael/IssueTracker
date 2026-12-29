package ru.nsu.issuetracker.taskmanagement.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.projectaccess.api.MemberAssignments;
import ru.nsu.issuetracker.taskmanagement.dto.TaskPerson;
import ru.nsu.issuetracker.taskmanagement.entity.Task;
import ru.nsu.issuetracker.taskmanagement.repository.TaskRepository;

@Service
public class TaskAssignmentService implements MemberAssignments {
    private final TaskRepository tasks;
    private final HistoryWriter history;

    public TaskAssignmentService(TaskRepository tasks, HistoryWriter history) {
        this.tasks = tasks;
        this.history = history;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void unassignMember(UUID projectId, UUID userId) {
        var assigned = tasks.assignedTo(projectId, userId);
        if (assigned.isEmpty()) {
            return;
        }
        var people = new HashMap<UUID, List<TaskPerson>>();
        for (var row : tasks.assignees(assigned.stream().map(Task::id).toList())) {
            people.computeIfAbsent(row.getTaskId(), key -> new ArrayList<>())
                    .add(new TaskPerson(row.getUserId(), row.getName()));
        }
        for (var task : assigned) {
            var before = people.get(task.id());
            var after = before.stream().filter(person -> !person.id().equals(userId)).toList();
            task.unassign(userId);
            history.record(EventType.TASK_UPDATED, projectId, task.id(), task.title(), task.id(),
                    List.of(history.change("assignees", before, after)));
        }
        tasks.flush();
    }
}
