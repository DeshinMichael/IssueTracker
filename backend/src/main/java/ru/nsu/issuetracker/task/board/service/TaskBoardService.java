package ru.nsu.issuetracker.task.board.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.task.board.dto.ProjectBoard;
import ru.nsu.issuetracker.task.management.dto.TaskFilter;
import ru.nsu.issuetracker.task.management.service.TaskReadService;
import ru.nsu.issuetracker.workflow.api.WorkflowQueries;

@Service
public class TaskBoardService {
    private final ProjectAccess access;
    private final WorkflowQueries workflows;
    private final TaskReadService tasks;

    public TaskBoardService(ProjectAccess access, WorkflowQueries workflows, TaskReadService tasks) {
        this.access = access;
        this.workflows = workflows;
        this.tasks = tasks;
    }

    @Transactional(readOnly = true)
    public ProjectBoard board(UUID projectId, TaskFilter filter) {
        var context = access.require(projectId, ProjectAction.VIEW_BOARD, PermissionScope.project(projectId));
        return new ProjectBoard(ProjectSummary.from(context), workflows.board(projectId), tasks.cards(projectId, filter));
    }
}
