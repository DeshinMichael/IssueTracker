package ru.nsu.issuetracker.workflow.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.workflow.entity.WorkflowColumn;

public interface WorkflowColumnRepository extends JpaRepository<WorkflowColumn, UUID> {
    java.util.Optional<WorkflowColumn> findByIdAndWorkflowId(UUID id, UUID workflowId);
    java.util.List<WorkflowColumn> findByWorkflowIdOrderByPositionAsc(UUID workflowId);
}
