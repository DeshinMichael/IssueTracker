package ru.nsu.issuetracker.workflow.entity;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "workflow_columns")
public class WorkflowColumn {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID workflowId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false)
    private int position;

    protected WorkflowColumn() { }

    public WorkflowColumn(UUID id, UUID workflowId, String name, int position) {
        this.id = id;
        this.workflowId = workflowId;
        this.name = name;
        this.position = position;
    }

    public UUID id() {
        return id;
    }

    public UUID workflowId() {
        return workflowId;
    }

    public String name() {
        return name;
    }

    public int position() {
        return position;
    }

    public void rename(String name) {
        this.name = name;
    }

    public void moveTo(int position) {
        this.position = position;
    }
}
