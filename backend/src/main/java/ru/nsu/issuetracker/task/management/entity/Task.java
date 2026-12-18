package ru.nsu.issuetracker.task.management.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "tasks")
public class Task {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID projectId;

    @Column(nullable = false)
    private UUID workflowId;

    @Column(nullable = false)
    private UUID columnId;

    @Column(nullable = false)
    private UUID creatorId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 5000)
    private String description;

    @Column(nullable = false, length = 20)
    private String priority;

    private Instant dueDate;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(name = "task_assignees", joinColumns = @JoinColumn(name = "task_id"))
    @OrderColumn(name = "position")
    private List<TaskAssignee> assignees = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "task_tags", joinColumns = @JoinColumn(name = "task_id"))
    @Column(name = "name", nullable = false, length = 30)
    @OrderColumn(name = "position")
    private List<String> tags = new ArrayList<>();

    protected Task() { }

    public Task(UUID id, UUID projectId, UUID workflowId, UUID columnId, UUID creatorId,
            String title, String description, String priority, Instant dueDate, int position,
            Instant createdAt, List<UUID> assigneeIds, List<String> tags) {
        this.id = id;
        this.projectId = projectId;
        this.workflowId = workflowId;
        this.columnId = columnId;
        this.creatorId = creatorId;
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.dueDate = dueDate;
        this.position = position;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.assignees = new ArrayList<>(assigneeIds.stream().map(user -> new TaskAssignee(projectId, user)).toList());
        this.tags = new ArrayList<>(tags);
    }

    public UUID id() { return id; }
    public UUID projectId() { return projectId; }
    public UUID workflowId() { return workflowId; }
    public UUID columnId() { return columnId; }
    public UUID creatorId() { return creatorId; }
    public String title() { return title; }
    public String description() { return description; }
    public String priority() { return priority; }
    public Instant dueDate() { return dueDate; }
    public int position() { return position; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }

    public Instant nextUpdate() {
        var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        return now.isAfter(updatedAt) ? now : updatedAt.plus(1, ChronoUnit.MICROS);
    }

    public void unassign(UUID userId) {
        if (assignees.removeIf(person -> person.userId().equals(userId))) {
            updatedAt = nextUpdate();
        }
    }

    public void updateDetails(String title, String description, String priority, Instant dueDate,
            List<UUID> assigneeIds, List<String> tags, Instant changedAt) {
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.dueDate = dueDate;
        if (!assigneeIds.equals(assignees.stream().map(TaskAssignee::userId).toList())) {
            assignees.clear();
            assigneeIds.forEach(id -> assignees.add(new TaskAssignee(projectId, id)));
        }
        if (!this.tags.equals(tags)) {
            this.tags.clear();
            this.tags.addAll(tags);
        }
        updatedAt = changedAt;
    }

    public void moveTo(UUID columnId, int position, Instant changedAt) {
        this.columnId = columnId;
        this.position = position;
        this.updatedAt = changedAt;
    }
}
