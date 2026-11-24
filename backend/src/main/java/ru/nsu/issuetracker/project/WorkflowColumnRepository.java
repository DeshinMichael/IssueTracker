package ru.nsu.issuetracker.project;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowColumnRepository extends JpaRepository<WorkflowColumn, UUID> {
    java.util.List<WorkflowColumn> findByWorkflowIdOrderByPositionAsc(UUID workflowId);
}
