package ru.nsu.issuetracker.project;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowTransitionRepository extends JpaRepository<WorkflowTransition, UUID> {
    java.util.List<WorkflowTransition> findByWorkflowIdOrderByIdAsc(UUID workflowId);
}
