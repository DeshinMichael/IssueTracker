package ru.nsu.issuetracker.project.membership.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    public record MemberList(List<MemberDetails> items) { }
}
