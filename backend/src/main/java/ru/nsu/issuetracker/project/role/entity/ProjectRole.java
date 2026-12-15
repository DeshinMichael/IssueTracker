package ru.nsu.issuetracker.project.role.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "roles")
public class ProjectRole {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID projectId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private boolean hasAllPermissions;

    protected ProjectRole() { }

    public ProjectRole(UUID id, UUID projectId, String name, boolean hasAllPermissions) {
        this.id = id;
        this.projectId = projectId;
        this.name = name;
        this.hasAllPermissions = hasAllPermissions;
    }

    public UUID id() {
        return id;
    }

    public UUID projectId() {
        return projectId;
    }

    public String name() {
        return name;
    }

    public boolean hasAllPermissions() {
        return hasAllPermissions;
    }
}
