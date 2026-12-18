package ru.nsu.issuetracker.task.board.controller;

import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.task.board.dto.BoardRequest;
import ru.nsu.issuetracker.task.board.dto.ProjectBoard;
import ru.nsu.issuetracker.task.board.service.TaskBoardService;
import ru.nsu.issuetracker.task.management.dto.TaskRequestIds;

@RestController
@RequestMapping("/api/projects")
public class TaskBoardController {
    private final TaskBoardService boards;

    public TaskBoardController(TaskBoardService boards) {
        this.boards = boards;
    }

    @GetMapping("/{projectId}/board")
    public ProjectBoard board(@PathVariable String projectId, @RequestParam MultiValueMap<String, String> query) {
        return boards.board(TaskRequestIds.parse(projectId), BoardRequest.parse(query));
    }
}
