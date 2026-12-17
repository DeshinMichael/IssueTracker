package ru.nsu.issuetracker.project.invitation.dto;

import java.util.Locale;
import java.util.UUID;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateInvitation(@NotBlank @Email @Size(max = 254) String email, UUID roleId) {
    public CreateInvitation {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
