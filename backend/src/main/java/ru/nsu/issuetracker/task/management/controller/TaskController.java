package ru.nsu.issuetracker.task.management.controller;

import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.task.management.dto.CreateTaskRequest;
import ru.nsu.issuetracker.task.management.dto.MoveTaskRequest;
import ru.nsu.issuetracker.task.board.dto.ProjectBoard;
import ru.nsu.issuetracker.task.management.dto.TaskDetails;
import ru.nsu.issuetracker.task.management.dto.TaskRequestIds;
import ru.nsu.issuetracker.task.board.service.TaskBoardService;
import ru.nsu.issuetracker.task.management.service.TaskService;

@RestController
@RequestMapping("/api/projects")
public class TaskController {
    private final TaskService tasks;
    private final TaskBoardService boards;

    public TaskController(TaskService tasks, TaskBoardService boards) {
        this.tasks = tasks;
        this.boards = boards;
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

    @GetMapping("/{projectId}/board")
    public ProjectBoard board(@PathVariable String projectId) {
        return boards.board(TaskRequestIds.parse(projectId));
    }

    @PostMapping("/{projectId}/tasks/{taskId}/move")
    public TaskDetails move(@PathVariable String projectId, @PathVariable String taskId, @RequestBody MoveTaskRequest input) {
        return tasks.move(TaskRequestIds.parse(projectId), TaskRequestIds.parse(taskId), input);
    }
}
