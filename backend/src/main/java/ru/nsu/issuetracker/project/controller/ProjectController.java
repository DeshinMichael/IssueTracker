package ru.nsu.issuetracker.project.controller;

import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.project.dto.CreateProjectRequest;
import ru.nsu.issuetracker.project.dto.ProjectBoard;
import ru.nsu.issuetracker.project.dto.ProjectList;
import ru.nsu.issuetracker.project.dto.ProjectSummary;
import ru.nsu.issuetracker.project.exception.InvalidProjectIdException;
import ru.nsu.issuetracker.project.service.ProjectService;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {
    private final ProjectService service;

    public ProjectController(ProjectService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ProjectSummary> create(@RequestBody CreateProjectRequest request) {
        var project = service.create(request);
        return ResponseEntity.created(URI.create("/api/projects/" + project.id() + "/board")).body(project);
    }

    @GetMapping
    public ProjectList list() {
        return service.list();
    }

    @GetMapping("/{id}/board")
    public ProjectBoard board(@PathVariable String id) {
        UUID projectId;
        try {
            projectId = UUID.fromString(id);
            if (!projectId.toString().equalsIgnoreCase(id)) {
                throw new InvalidProjectIdException();
            }
        } catch (IllegalArgumentException error) {
            throw new InvalidProjectIdException();
        }
        return service.board(projectId);
    }
}
