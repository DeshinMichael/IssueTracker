package ru.nsu.issuetracker.task.board.dto;

import java.util.List;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.task.management.dto.TaskCard;
import ru.nsu.issuetracker.workflow.api.WorkflowBoard;

public record ProjectBoard(ProjectSummary project, WorkflowBoard workflow, List<TaskCard> tasks) { }
