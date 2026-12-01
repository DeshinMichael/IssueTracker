package ru.nsu.issuetracker.auth.service;

import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import jakarta.validation.Validator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nsu.issuetracker.auth.dto.LoginRequest;
import ru.nsu.issuetracker.auth.dto.RegisterRequest;
import ru.nsu.issuetracker.auth.dto.UserSummary;
import ru.nsu.issuetracker.auth.exception.AuthException;
import ru.nsu.issuetracker.user.entity.User;
import ru.nsu.issuetracker.user.repository.UserRepository;
import ru.nsu.issuetracker.web.ApiError;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final Validator validator;
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwords, Validator validator) {
        this.users = users;
        this.passwords = passwords;
        this.validator = validator;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public UserSummary register(RegisterRequest request) {
        var errors = new ArrayList<ApiError.FieldError>();
        var email = email(request.email(), errors);
        var name = request.name() == null ? null : request.name().trim();
        length("name", name, 1, 120, errors);
        length("password", request.password(), 8, 128, errors);
        validate(errors);
        var user = new User(UUID.randomUUID(), name, email, passwords.encode(request.password()),
                Instant.now().truncatedTo(ChronoUnit.MICROS));
        try {
            return UserSummary.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException error) {
            if (error.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new AuthException(409, "EMAIL_ALREADY_EXISTS", List.of());
            }
            throw error;
        }
    }

    @Transactional(readOnly = true)
    public UserSummary login(LoginRequest request) {
        var errors = new ArrayList<ApiError.FieldError>();
        var email = email(request.email(), errors);
        length("password", request.password(), 8, 128, errors);
        validate(errors);
        var user = users.findByEmail(email).orElse(null);
        var hash = user == null || user.passwordHash() == null ? dummyHash : user.passwordHash();
        boolean matches = passwords.matches(request.password(), hash);
        if (user == null || user.passwordHash() == null || !matches) {
            throw new AuthException(401, "INVALID_CREDENTIALS", List.of());
        }
        return UserSummary.from(user);
    }

    @Transactional(readOnly = true)
    public UserSummary current(UUID id) {
        return users.findById(id).map(UserSummary::from)
                .orElseThrow(() -> new AuthException(401, "UNAUTHORIZED", List.of()));
    }

    private String email(String value, List<ApiError.FieldError> errors) {
        var normalized = value == null ? null : value.trim().toLowerCase(Locale.ROOT);
        length("email", normalized, 1, 254, errors);
        if (normalized != null && !normalized.isBlank()
                && !validator.validateValue(User.class, "email", normalized).isEmpty()) {
            errors.add(new ApiError.FieldError("email", "INVALID_FORMAT", "Некорректный email"));
        }
        return normalized;
    }

    private void length(String field, String value, int min, int max, List<ApiError.FieldError> errors) {
        String code = null;
        if (value == null || value.isEmpty() || (!"password".equals(field) && value.isBlank())) {
            code = "REQUIRED";
        } else {
            int size = value.codePointCount(0, value.length());
            if (size < min) {
                code = "TOO_SHORT";
            } else if (size > max) {
                code = "TOO_LONG";
            }
        }
        if (code != null) {
            errors.add(new ApiError.FieldError(field, code, "Проверьте поле"));
        }
    }

    private void validate(List<ApiError.FieldError> errors) {
        if (!errors.isEmpty()) {
            throw new AuthException(400, "VALIDATION_ERROR", errors);
        }
    }
}
