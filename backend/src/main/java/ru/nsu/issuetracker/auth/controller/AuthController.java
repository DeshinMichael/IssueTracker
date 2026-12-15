package ru.nsu.issuetracker.auth.controller;

import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.nsu.issuetracker.auth.dto.LoginRequest;
import ru.nsu.issuetracker.auth.dto.RegisterRequest;
import ru.nsu.issuetracker.auth.dto.UserSummary;
import ru.nsu.issuetracker.auth.service.AuthService;
import ru.nsu.issuetracker.security.AuthSession;
import ru.nsu.issuetracker.security.api.CurrentActor;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final AuthSession sessions;
    private final CurrentActor currentUser;

    public AuthController(AuthService auth, AuthSession sessions, CurrentActor currentUser) {
        this.auth = auth;
        this.sessions = sessions;
        this.currentUser = currentUser;
    }

    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("token", token.getToken()));
    }

    @PostMapping("/register")
    public ResponseEntity<UserSummary> register(@RequestBody RegisterRequest input,
            HttpServletRequest request, HttpServletResponse response) {
        var user = auth.register(input);
        sessions.login(user.id(), request, response);
        return ResponseEntity.status(201).body(user);
    }

    @PostMapping("/login")
    public UserSummary login(@RequestBody LoginRequest input, HttpServletRequest request, HttpServletResponse response) {
        var user = auth.login(input);
        sessions.login(user.id(), request, response);
        return user;
    }

    @GetMapping("/me")
    public UserSummary me() {
        return auth.current(currentUser.id());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        sessions.logout(request, response);
        return ResponseEntity.noContent().build();
    }
}
