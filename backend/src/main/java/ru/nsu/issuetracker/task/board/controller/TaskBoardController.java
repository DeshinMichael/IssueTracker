package ru.nsu.issuetracker.task.board.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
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
    public ResponseEntity<ProjectBoard> board(@PathVariable String projectId,
            @RequestParam MultiValueMap<String, String> query, @RequestHeader HttpHeaders headers) {
        var result = boards.board(TaskRequestIds.parse(projectId), BoardRequest.parse(query),
                headers.getOrEmpty(HttpHeaders.IF_NONE_MATCH));
        return ResponseEntity.status(result.board() == null ? HttpStatus.NOT_MODIFIED : HttpStatus.OK)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-cache")
                .header("X-Board-Version", Long.toString(result.version()))
                .eTag(result.etag())
                .body(result.board());
    }
}
