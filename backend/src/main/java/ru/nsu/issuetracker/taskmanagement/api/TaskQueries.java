package ru.nsu.issuetracker.taskmanagement.api;

import java.util.UUID;
import ru.nsu.issuetracker.taskmanagement.dto.TaskDetails;
import ru.nsu.issuetracker.taskmanagement.entity.Task;

public interface TaskQueries {
    Task requireTask(UUID projectId, UUID taskId);

    TaskDetails getTaskDetails(Task task);
}
