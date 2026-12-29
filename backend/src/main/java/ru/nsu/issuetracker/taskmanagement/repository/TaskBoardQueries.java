package ru.nsu.issuetracker.taskmanagement.repository;

import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.taskmanagement.dto.TaskFilter;
import ru.nsu.issuetracker.taskmanagement.entity.Task;

public interface TaskBoardQueries {
    List<Task> findForBoard(UUID projectId, TaskFilter filter);
}
