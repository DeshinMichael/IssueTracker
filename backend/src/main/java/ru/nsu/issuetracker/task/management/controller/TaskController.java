package ru.nsu.issuetracker.task.management.controller;

import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.history.api.HistoryRequest;
import ru.nsu.issuetracker.history.api.HistoryResponse;
import ru.nsu.issuetracker.task.management.dto.CreateTaskRequest;
import ru.nsu.issuetracker.task.management.dto.MoveTaskRequest;
import ru.nsu.issuetracker.task.management.dto.TaskDetails;
import ru.nsu.issuetracker.task.management.dto.TaskRequestIds;
import ru.nsu.issuetracker.task.management.service.TaskService;
import ru.nsu.issuetracker.task.tag.entity.Tag;
import ru.nsu.issuetracker.task.tag.service.TagService;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/projects")
public class TaskController {
    private final TaskService tasks;
    private final TagService tags;

    public TaskController(TaskService tasks, TagService tags) {
        this.tasks = tasks;
        this.tags = tags;
    }

    @GetMapping("/{projectId}/tags")
    public Map<String, List<Tag>> tags(@PathVariable String projectId) {
        return Map.of("items", tags.options(TaskRequestIds.parse(projectId)));
    }

    @PostMapping("/{projectId}/tasks")
    public ResponseEntity<TaskDetails> create(@PathVariable String projectId, @RequestBody CreateTaskRequest input) {
        var task = tasks.create(TaskRequestIds.parse(projectId), input);
        return ResponseEntity.created(URI.create("/api/projects/" + task.projectId() + "/tasks/" + task.id())).body(task);
    }

    @GetMapping("/{projectId}/tasks/{taskId}")
    public TaskDetails get(@PathVariable String projectId, @PathVariable String taskId) {
        return tasks.get(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId));
    }

    @GetMapping("/{projectId}/tasks/{taskId}/history")
    public HistoryResponse history(@PathVariable String projectId, @PathVariable String taskId,
            @RequestParam MultiValueMap<String, String> query) {
        return tasks.history(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId), HistoryRequest.task(query));
    }

    @DeleteMapping("/{projectId}/tasks/{taskId}")
    public ResponseEntity<Void> delete(@PathVariable String projectId, @PathVariable String taskId) {
        tasks.delete(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{projectId}/tasks/{taskId}")
    public TaskDetails update(@PathVariable String projectId, @PathVariable String taskId, @RequestBody JsonNode patch) {
        return tasks.update(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId), patch);
    }

    @PostMapping("/{projectId}/tasks/{taskId}/move")
    public TaskDetails move(@PathVariable String projectId, @PathVariable String taskId, @RequestBody MoveTaskRequest input) {
        return tasks.move(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId), input);
    }
}
