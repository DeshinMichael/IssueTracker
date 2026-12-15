package ru.nsu.issuetracker.project.membership.entity;

import java.io.Serializable;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record ProjectMemberId(
        @Column(name = "project_id") UUID projectId,
        @Column(name = "user_id") UUID userId) implements Serializable { }
