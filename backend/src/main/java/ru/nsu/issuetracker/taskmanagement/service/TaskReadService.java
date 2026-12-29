package ru.nsu.issuetracker.taskmanagement.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.taskmanagement.api.TaskCardQueries;
import ru.nsu.issuetracker.taskmanagement.api.TaskQueries;
import ru.nsu.issuetracker.taskmanagement.dto.TaskCard;
import ru.nsu.issuetracker.taskmanagement.dto.TaskDetails;
import ru.nsu.issuetracker.taskmanagement.dto.TaskFilter;
import ru.nsu.issuetracker.taskmanagement.dto.TaskPerson;
import ru.nsu.issuetracker.taskmanagement.entity.Task;
import ru.nsu.issuetracker.taskmanagement.exception.TaskException;
import ru.nsu.issuetracker.taskmanagement.repository.TaskRepository;
import ru.nsu.issuetracker.user.repository.UserRepository;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TaskReadService implements TaskQueries, TaskCardQueries {
    private final TaskRepository tasks;
    private final UserRepository users;

    public TaskReadService(TaskRepository tasks, UserRepository users) {
        this.tasks = tasks;
        this.users = users;
    }

    @Override
    public Task requireTask(UUID projectId, UUID taskId) {
        return tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
    }

    @Override
    public TaskDetails getTaskDetails(Task task) {
        var refs = references(List.of(task));
        return new TaskDetails(task.id(), task.projectId(), task.columnId(), task.title(), task.description(),
                task.priority(), refs.assignees().getOrDefault(task.id(), List.of()),
                refs.tags().getOrDefault(task.id(), List.of()), task.dueDate(), task.position(),
                refs.people().get(task.creatorId()), task.createdAt(), task.updatedAt());
    }

    @Override
    public List<TaskCard> listTaskCards(UUID projectId, TaskFilter filter) {
        var found = tasks.findForBoard(projectId, filter);
        if (found.isEmpty()) {
            return List.of();
        }
        var refs = references(found);
        return found.stream().map(task -> new TaskCard(task.id(), task.title(), task.columnId(), task.position(),
                task.priority(), refs.assignees().getOrDefault(task.id(), List.of()),
                refs.tags().getOrDefault(task.id(), List.of()), task.dueDate(), task.createdAt())).toList();
    }

    private References references(List<Task> found) {
        var ids = found.stream().map(Task::id).toList();
        var people = new HashMap<UUID, TaskPerson>();
        var assignees = new HashMap<UUID, List<TaskPerson>>();
        var tags = new HashMap<UUID, List<String>>();
        for (var row : tasks.assignees(ids)) {
            var person = new TaskPerson(row.getUserId(), row.getName());
            people.put(person.id(), person);
            assignees.computeIfAbsent(row.getTaskId(), key -> new ArrayList<>()).add(person);
        }
        var creators = new HashSet<>(found.stream().map(Task::creatorId).toList());
        creators.removeAll(people.keySet());
        if (!creators.isEmpty()) {
            for (var user : users.findAllById(creators)) {
                people.put(user.id(), new TaskPerson(user.id(), user.displayName()));
            }
        }
        for (var row : tasks.tags(ids)) {
            tags.computeIfAbsent(row.getTaskId(), key -> new ArrayList<>()).add(row.getName());
        }
        return new References(people, assignees, tags);
    }

    private record References(Map<UUID, TaskPerson> people, Map<UUID, List<TaskPerson>> assignees,
            Map<UUID, List<String>> tags) { }
}
