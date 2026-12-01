package ru.nsu.issuetracker.security;

import java.util.List;
import java.util.UUID;
import java.time.Duration;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;

@Component
public class AuthSession {
    private final SecurityContextRepository contexts;
    private final SessionAuthenticationStrategy sessions;
    private final CsrfTokenRepository csrf;

    public AuthSession(SecurityContextRepository contexts, SessionAuthenticationStrategy sessions, CsrfTokenRepository csrf) {
        this.contexts = contexts;
        this.sessions = sessions;
        this.csrf = csrf;
    }

    public void login(UUID user, HttpServletRequest request, HttpServletResponse response) {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, List.of());
        sessions.onAuthentication(authentication, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
    }

    public void logout(HttpServletRequest request, HttpServletResponse response) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        csrf.saveToken(null, request, response);
        var logout = new SecurityContextLogoutHandler();
        logout.setSecurityContextRepository(contexts);
        logout.logout(request, response, authentication);
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("SESSION_ID", "").path("/")
                .httpOnly(true).sameSite("Lax").maxAge(Duration.ZERO).build().toString());
    }
}
