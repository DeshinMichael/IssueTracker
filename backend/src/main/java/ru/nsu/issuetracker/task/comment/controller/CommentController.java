package ru.nsu.issuetracker.task.comment.controller;

import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.task.comment.dto.CommentRequest;
import ru.nsu.issuetracker.task.comment.entity.Comment;
import ru.nsu.issuetracker.task.comment.service.CommentService;
import ru.nsu.issuetracker.task.management.dto.TaskRequestIds;
import ru.nsu.issuetracker.task.management.exception.TaskException;

@RestController
@RequestMapping("/api/projects/{projectId}/tasks/{taskId}/comments")
public class CommentController {
    private final CommentService comments;

    public CommentController(CommentService comments) {
        this.comments = comments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Comment add(@PathVariable String projectId, @PathVariable String taskId, @RequestBody CommentRequest input) {
        return comments.add(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId), input);
    }

    @PatchMapping("/{commentId}")
    public Comment update(@PathVariable String projectId, @PathVariable String taskId,
            @PathVariable String commentId, @RequestBody CommentRequest input) {
        return comments.update(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId),
                TaskRequestIds.parse(commentId), input);
    }

    @DeleteMapping("/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String projectId, @PathVariable String taskId, @PathVariable String commentId) {
        comments.delete(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId), TaskRequestIds.parse(commentId));
    }

    @GetMapping
    public CommentService.CommentPage list(@PathVariable String projectId, @PathVariable String taskId,
            @RequestParam MultiValueMap<String, String> query) {
        if (!Set.of("limit", "offset").containsAll(query.keySet())
                || query.values().stream().anyMatch(values -> values.size() != 1)) {
            throw new TaskException(400, "INVALID_REQUEST");
        }
        try {
            int limit = query.containsKey("limit") ? Integer.parseInt(query.getFirst("limit")) : 50;
            int offset = query.containsKey("offset") ? Integer.parseInt(query.getFirst("offset")) : 0;
            if (limit < 1 || limit > 100 || offset < 0) {
                throw new TaskException(400, "INVALID_REQUEST");
            }
            return comments.list(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId), limit, offset);
        } catch (NumberFormatException error) {
            throw new TaskException(400, "INVALID_REQUEST");
        }
    }
}
