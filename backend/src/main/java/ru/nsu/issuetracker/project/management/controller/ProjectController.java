package ru.nsu.issuetracker.project.management.controller;

import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.project.management.dto.CreateProjectRequest;
import ru.nsu.issuetracker.project.management.dto.ProjectList;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.project.management.service.ProjectService;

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
}
