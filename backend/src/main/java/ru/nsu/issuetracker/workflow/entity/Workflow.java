package ru.nsu.issuetracker.workflow.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "workflows")
public class Workflow {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private UUID projectId;

    @Column(nullable = false)
    private UUID startColumnId;

    protected Workflow() { }

    public Workflow(UUID id, UUID projectId, UUID startColumnId) {
        this.id = id;
        this.projectId = projectId;
        this.startColumnId = startColumnId;
    }

    public UUID id() {
        return id;
    }

    public UUID projectId() {
        return projectId;
    }

    public UUID startColumnId() {
        return startColumnId;
    }

    public void startAt(UUID columnId) {
        startColumnId = columnId;
    }
}
