package ru.nsu.issuetracker.project.membership.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.project.membership.dto.MemberDetails;
import ru.nsu.issuetracker.project.membership.service.ProjectMemberService;

@RestController
@RequestMapping("/api/projects/{projectId}/members")
public class ProjectMemberController {
    private final ProjectMemberService service;

    public ProjectMemberController(ProjectMemberService service) {
        this.service = service;
    }

    @GetMapping
    public MemberList list(@PathVariable UUID projectId) {
        return new MemberList(service.list(projectId));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> remove(@PathVariable UUID projectId, @PathVariable UUID userId) {
        service.remove(projectId, userId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{userId}")
    public MemberDetails assign(@PathVariable UUID projectId, @PathVariable UUID userId,
            @RequestBody AssignRoleRequest request) {
        return service.assign(projectId, userId, request.roleId());
    }

    public record AssignRoleRequest(UUID roleId) { }
    public record MemberList(List<MemberDetails> items) { }
}
