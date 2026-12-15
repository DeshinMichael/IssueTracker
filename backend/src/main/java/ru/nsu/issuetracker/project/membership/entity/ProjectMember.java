package ru.nsu.issuetracker.project.membership.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Table;

@Entity
@Table(name = "project_members")
public class ProjectMember {
    @EmbeddedId
    private ProjectMemberId id;

    @Column(nullable = false)
    private UUID roleId;

    protected ProjectMember() { }

    public ProjectMember(ProjectMemberId id, UUID roleId) {
        this.id = id;
        this.roleId = roleId;
    }

    public ProjectMemberId id() {
        return id;
    }

    public UUID roleId() {
        return roleId;
    }
}
