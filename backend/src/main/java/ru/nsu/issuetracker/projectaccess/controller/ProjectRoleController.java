package ru.nsu.issuetracker.projectaccess.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.projectaccess.dto.CreateRoleRequest;
import ru.nsu.issuetracker.projectaccess.dto.RoleDetails;
import ru.nsu.issuetracker.projectaccess.service.ProjectRoleService;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/projects/{projectId}/roles")
public class ProjectRoleController {
    private final ProjectRoleService service;

    public ProjectRoleController(ProjectRoleService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoleDetails create(@PathVariable UUID projectId, @RequestBody CreateRoleRequest request) {
        return service.create(projectId, request);
    }

    @PatchMapping("/{roleId}")
    public RoleDetails update(@PathVariable UUID projectId, @PathVariable UUID roleId, @RequestBody JsonNode input) {
        return service.update(projectId, roleId, input);
    }

    @DeleteMapping("/{roleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID projectId, @PathVariable UUID roleId) {
        service.delete(projectId, roleId);
    }

    @GetMapping
    public RoleList list(@PathVariable UUID projectId) {
        return new RoleList(service.list(projectId));
    }

    public record RoleList(List<RoleDetails> items) { }
}
