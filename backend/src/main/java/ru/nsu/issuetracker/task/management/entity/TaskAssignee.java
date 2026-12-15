package ru.nsu.issuetracker.task.management.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class TaskAssignee {
    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    protected TaskAssignee() { }

    public TaskAssignee(UUID projectId, UUID userId) {
        this.projectId = projectId;
        this.userId = userId;
    }

    public UUID userId() {
        return userId;
    }
}
