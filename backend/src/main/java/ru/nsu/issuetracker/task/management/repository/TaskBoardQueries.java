package ru.nsu.issuetracker.task.management.repository;

import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.task.management.dto.TaskFilter;
import ru.nsu.issuetracker.task.management.entity.Task;

public interface TaskBoardQueries {
    List<Task> findForBoard(UUID projectId, TaskFilter filter);
}
