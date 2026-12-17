package ru.nsu.issuetracker.workflow.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "transitions")
public class WorkflowTransition {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID workflowId;

    @Column(nullable = false)
    private UUID sourceId;

    @Column(nullable = false)
    private UUID targetId;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private TransitionKind kind;

    protected WorkflowTransition() { }

    public WorkflowTransition(UUID id, UUID workflowId, UUID sourceId, UUID targetId, TransitionKind kind) {
        this.id = id;
        this.workflowId = workflowId;
        this.sourceId = sourceId;
        this.targetId = targetId;
        this.kind = kind;
    }

    public UUID id() {
        return id;
    }

    public UUID workflowId() {
        return workflowId;
    }

    public UUID sourceId() {
        return sourceId;
    }

    public UUID targetId() {
        return targetId;
    }

    public TransitionKind kind() {
        return kind;
    }

    public void changeKind(TransitionKind kind) {
        this.kind = kind;
    }
}
