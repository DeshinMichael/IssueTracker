package ru.nsu.issuetracker.workflow.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;

public interface WorkflowTransitionRepository extends JpaRepository<WorkflowTransition, UUID> {
    boolean existsByWorkflowIdAndSourceIdAndTargetId(UUID workflowId, UUID sourceId, UUID targetId);

    @Query("""
            select t from WorkflowTransition t join WorkflowColumn c on c.id = t.sourceId
            where t.workflowId = :workflowId order by c.position, t.id
            """)
    java.util.List<WorkflowTransition> findOrderedByWorkflowId(@Param("workflowId") UUID workflowId);
}
