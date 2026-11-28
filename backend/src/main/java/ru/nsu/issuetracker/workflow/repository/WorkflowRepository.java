package ru.nsu.issuetracker.workflow.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.workflow.entity.Workflow;

public interface WorkflowRepository extends JpaRepository<Workflow, UUID> {
    java.util.Optional<Workflow> findByProjectId(UUID projectId);
}
