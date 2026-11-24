package ru.nsu.issuetracker.project;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class ProjectUser {
    @Id
    private UUID id;

    @Column(nullable = false, length = 120)
    private String displayName;

    protected ProjectUser() { }

    public ProjectUser(UUID id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public UUID id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }
}
