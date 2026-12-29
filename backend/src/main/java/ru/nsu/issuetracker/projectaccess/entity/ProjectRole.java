package ru.nsu.issuetracker.projectaccess.entity;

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

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private boolean isSystem;

    protected ProjectRole() { }

    public ProjectRole(UUID id, UUID projectId, String name, boolean hasAllPermissions) {
        this(id, projectId, name, null, true, hasAllPermissions);
    }

    public ProjectRole(UUID id, UUID projectId, String name, String description, boolean isSystem,
            boolean hasAllPermissions) {
        this.description = description;
        this.isSystem = isSystem;
        this.id = id;
        this.projectId = projectId;
        this.name = name;
        this.hasAllPermissions = hasAllPermissions;
    }

    public void update(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public boolean isSystem() {
        return isSystem;
    }

    public String description() {
        return description;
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
