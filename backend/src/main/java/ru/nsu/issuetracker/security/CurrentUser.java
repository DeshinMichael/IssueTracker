package ru.nsu.issuetracker.security;

import java.util.UUID;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import ru.nsu.issuetracker.security.api.CurrentActor;

@Component
public class CurrentUser implements CurrentActor {
    @Override
    public UUID id() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UUID userId)) {
            throw new AuthenticationCredentialsNotFoundException("No current user");
        }
        return userId;
    }
}
