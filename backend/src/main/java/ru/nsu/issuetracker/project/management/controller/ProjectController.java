package ru.nsu.issuetracker.project.management.controller;

import java.net.URI;
import java.util.UUID;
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
import ru.nsu.issuetracker.project.management.dto.CreateProjectRequest;
import ru.nsu.issuetracker.project.management.dto.ProjectList;
import ru.nsu.issuetracker.project.management.dto.ProjectSummary;
import ru.nsu.issuetracker.project.management.dto.UpdateProjectRequest;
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

    @PatchMapping("/{projectId}")
    public ProjectSummary update(@PathVariable UUID projectId, @RequestBody UpdateProjectRequest request) {
        return service.update(projectId, request);
    }

    @GetMapping("/{projectId}/history")
    public HistoryResponse history(@PathVariable UUID projectId, @RequestParam MultiValueMap<String, String> query) {
        return service.history(projectId, HistoryRequest.project(query));
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> delete(@PathVariable UUID projectId, @RequestBody DeleteProjectRequest request) {
        service.delete(projectId, request.confirmationName());
        return ResponseEntity.noContent().build();
    }

    public record DeleteProjectRequest(String confirmationName) { }

    @GetMapping
    public ProjectList list() {
        return service.list();
    }
}
