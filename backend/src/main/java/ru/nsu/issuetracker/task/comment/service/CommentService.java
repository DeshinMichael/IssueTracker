package ru.nsu.issuetracker.task.comment.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.task.comment.entity.Comment;
import ru.nsu.issuetracker.task.comment.repository.CommentRepository;
import ru.nsu.issuetracker.task.management.entity.Task;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import ru.nsu.issuetracker.task.management.repository.TaskRepository;

@Service
public class CommentService {
    private final ProjectAccess access;
    private final TaskRepository tasks;
    private final CommentRepository comments;

    public CommentService(ProjectAccess access, TaskRepository tasks, CommentRepository comments) {
        this.access = access;
        this.tasks = tasks;
        this.comments = comments;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CommentPage list(UUID projectId, UUID taskId, int limit, int offset) {
        access.require(projectId, ProjectAction.VIEW_TASK, PermissionScope.task(projectId, taskId));
        task(projectId, taskId);
        return new CommentPage(comments.list(taskId, limit, offset), comments.count(taskId));
    }

    private Task task(UUID projectId, UUID taskId) {
        return tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
    }

    public record CommentPage(List<Comment> items, long total) { }
}
