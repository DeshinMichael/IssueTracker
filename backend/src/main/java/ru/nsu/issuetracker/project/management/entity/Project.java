package ru.nsu.issuetracker.project.management.entity;

import java.util.UUID;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "projects")
public class Project {
    @Id
    private UUID id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false, length = 20)
    private String boardType;

    @Column(nullable = false)
    private Instant createdAt;

    protected Project() { }

    public Project(UUID id, String name, String description, String boardType, Instant createdAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.boardType = boardType;
        this.createdAt = createdAt;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String description() {
        return description;
    }

    public String boardType() {
        return boardType;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
