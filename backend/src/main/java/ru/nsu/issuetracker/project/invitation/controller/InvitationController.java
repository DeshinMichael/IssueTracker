package ru.nsu.issuetracker.project.invitation.controller;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.project.invitation.dto.CreateInvitation;
import ru.nsu.issuetracker.project.invitation.dto.ProjectInvitation;
import ru.nsu.issuetracker.project.invitation.service.InvitationService;

@RestController
@RequestMapping("/api")
public class InvitationController {
    private final InvitationService service;

    public InvitationController(InvitationService service) {
        this.service = service;
    }

    @PostMapping("/projects/{projectId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectInvitation invite(@PathVariable UUID projectId, @RequestBody CreateInvitation request) {
        return service.invite(projectId, request);
    }
}
