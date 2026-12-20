package ru.nsu.issuetracker.task.comment.service;

import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.history.api.HistoryWriter;
import ru.nsu.issuetracker.history.model.EventType;
import ru.nsu.issuetracker.project.api.BoardRevision;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAccess;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ProjectContext;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.security.api.CurrentActor;
import ru.nsu.issuetracker.task.comment.dto.CommentRequest;
import ru.nsu.issuetracker.task.comment.entity.Comment;
import ru.nsu.issuetracker.task.comment.repository.CommentRepository;
import ru.nsu.issuetracker.task.management.entity.Task;
import ru.nsu.issuetracker.task.management.exception.TaskException;
import ru.nsu.issuetracker.task.management.repository.TaskRepository;

@Service
public class CommentService {
    private final ProjectAccess access;
    private final BoardRevision revisions;
    private final TaskRepository tasks;
    private final CommentRepository comments;
    private final CurrentActor actor;
    private final HistoryWriter history;

    public CommentService(ProjectAccess access, TaskRepository tasks, CommentRepository comments,
            CurrentActor actor, HistoryWriter history, BoardRevision revisions) {
        this.actor = actor;
        this.history = history;
        this.access = access;
        this.revisions = revisions;
        this.tasks = tasks;
        this.comments = comments;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CommentPage list(UUID projectId, UUID taskId, int limit, int offset) {
        access.require(projectId, ProjectAction.VIEW_TASK, PermissionScope.task(projectId, taskId));
        task(projectId, taskId);
        return new CommentPage(comments.list(taskId, limit, offset), comments.count(taskId));
    }

    @Transactional
    public Comment add(UUID projectId, UUID taskId, CommentRequest input) {
        lockForComment(projectId, taskId);
        var comment = comments.add(taskId, actor.id(), input.normalized());
        revisions.advanceBoardVersion(projectId);
        history.record(EventType.COMMENT_ADDED, projectId, comment.id(), comment.text(), taskId,
                List.of(history.change("text", null, comment.text())));
        return comment;
    }

    @Transactional
    public Comment update(UUID projectId, UUID taskId, UUID commentId, CommentRequest input) {
        lockForComment(projectId, taskId);
        var before = find(taskId, commentId);
        requireAuthor(before);
        var text = input.normalized();
        if (before.text().equals(text)) {
            return before;
        }
        var updated = comments.update(taskId, commentId, text);
        revisions.advanceBoardVersion(projectId);
        history.record(EventType.COMMENT_UPDATED, projectId, commentId, updated.text(), taskId,
                List.of(history.change("text", before.text(), updated.text())));
        return updated;
    }

    @Transactional
    public void delete(UUID projectId, UUID taskId, UUID commentId) {
        var context = lockForComment(projectId, taskId);
        var comment = find(taskId, commentId);
        if (!context.hasAllPermissions()) {
            requireAuthor(comment);
        }
        comments.delete(taskId, commentId);
        revisions.advanceBoardVersion(projectId);
        history.record(EventType.COMMENT_DELETED, projectId, commentId, comment.text(), taskId,
                List.of(history.change("text", comment.text(), null)));
    }

    private Comment find(UUID taskId, UUID commentId) {
        return comments.find(taskId, commentId)
                .orElseThrow(() -> new TaskException(404, "COMMENT_NOT_FOUND"));
    }

    private void requireAuthor(Comment comment) {
        if (!actor.id().equals(comment.author().id())) {
            throw new AccessDeniedException("Only the comment author can perform this action");
        }
    }

    private ProjectContext lockForComment(UUID projectId, UUID taskId) {
        access.lockForChange(projectId, ProjectAction.VIEW_TASK, PermissionScope.task(projectId, taskId));
        var task = task(projectId, taskId);
        return access.require(projectId, ProjectAction.COMMENT_TASK,
                new PermissionScope(projectId, ScopeKind.TASK, taskId, task.columnId()));
    }

    private Task task(UUID projectId, UUID taskId) {
        return tasks.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new TaskException(404, "TASK_NOT_FOUND"));
    }

    public record CommentPage(List<Comment> items, long total) { }
}
