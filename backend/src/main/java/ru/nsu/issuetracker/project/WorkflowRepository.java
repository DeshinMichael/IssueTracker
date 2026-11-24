package ru.nsu.issuetracker.project;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowRepository extends JpaRepository<Workflow, UUID> {
    java.util.Optional<Workflow> findByProjectId(UUID projectId);
}
