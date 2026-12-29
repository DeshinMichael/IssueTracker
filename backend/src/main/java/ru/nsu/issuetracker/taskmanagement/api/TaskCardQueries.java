package ru.nsu.issuetracker.taskmanagement.api;

import java.util.List;
import java.util.UUID;
import ru.nsu.issuetracker.taskmanagement.dto.TaskCard;
import ru.nsu.issuetracker.taskmanagement.dto.TaskFilter;

public interface TaskCardQueries {
    List<TaskCard> listTaskCards(UUID projectId, TaskFilter filter);
}
