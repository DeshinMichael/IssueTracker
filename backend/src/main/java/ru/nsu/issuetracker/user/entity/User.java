package ru.nsu.issuetracker.user.entity;

import java.util.UUID;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;

@Entity
@Table(name = "users")
public class User {
    @Id
    private UUID id;

    @Column(nullable = false, length = 120)
    private String displayName;

    @Email
    @Column(length = 254, unique = true)
    private String email;

    @Column(length = 512)
    private String passwordHash;

    @Column(nullable = false)
    private Instant createdAt;

    protected User() { }

    public User(UUID id, String displayName) {
        this(id, displayName, null, null, Instant.now());
    }

    public User(UUID id, String displayName, String email, String passwordHash, Instant createdAt) {
        this.id = id;
        this.displayName = displayName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.createdAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String email() {
        return email;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
