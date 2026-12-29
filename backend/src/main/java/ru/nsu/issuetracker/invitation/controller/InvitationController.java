package ru.nsu.issuetracker.invitation.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.invitation.dto.CreateInvitation;
import ru.nsu.issuetracker.invitation.dto.ProjectInvitation;
import ru.nsu.issuetracker.invitation.entity.InvitationState;
import ru.nsu.issuetracker.invitation.service.InvitationService;
import ru.nsu.issuetracker.project.dto.ProjectSummary;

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

    @GetMapping("/projects/{projectId}/invitations")
    public Items<ProjectInvitation> list(@PathVariable UUID projectId,
            @RequestParam(required = false) InvitationState status) {
        return new Items<>(service.list(projectId, status));
    }

    @DeleteMapping("/projects/{projectId}/invitations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID projectId, @PathVariable UUID id) {
        service.revoke(projectId, id);
    }

    @PostMapping("/projects/{projectId}/invitations/{id}/resend")
    public ProjectInvitation resend(@PathVariable UUID projectId, @PathVariable UUID id) {
        return service.resend(projectId, id);
    }

    @GetMapping("/invitations")
    public Items<InvitationService.Incoming> incoming() {
        return new Items<>(service.incoming());
    }

    @GetMapping("/invitations/{token}")
    public ResponseEntity<InvitationService.Preview> preview(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.preview(token));
    }

    @PostMapping("/invitations/{token}/accept")
    public ProjectSummary acceptByToken(@PathVariable String token) {
        return service.respondByToken(token, true);
    }

    @PostMapping("/invitations/{token}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void declineByToken(@PathVariable String token) {
        service.respondByToken(token, false);
    }

    @PostMapping("/invitations/by-id/{id}/accept")
    public ProjectSummary accept(@PathVariable UUID id) {
        return service.respond(id, true);
    }

    @PostMapping("/invitations/by-id/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decline(@PathVariable UUID id) {
        service.respond(id, false);
    }

    public record Items<T>(List<T> items) { }
}
