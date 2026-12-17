package ru.nsu.issuetracker.workflow.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.nsu.issuetracker.workflow.entity.WorkflowTransition;

public interface WorkflowTransitionRepository extends JpaRepository<WorkflowTransition, UUID> {
    java.util.Optional<WorkflowTransition> findByIdAndWorkflowId(UUID id, UUID workflowId);

    @Query("""
            select t from WorkflowTransition t join Workflow w on w.id = t.workflowId
            where w.projectId = :projectId and t.workflowId = :workflowId
            and t.sourceId = :sourceId and t.targetId = :targetId
            """)
    java.util.Optional<WorkflowTransition> findTransition(@Param("projectId") UUID projectId,
            @Param("workflowId") UUID workflowId, @Param("sourceId") UUID sourceId, @Param("targetId") UUID targetId);

    @Query("""
            select t from WorkflowTransition t join WorkflowColumn c on c.id = t.sourceId
            where t.workflowId = :workflowId order by c.position, t.id
            """)
    java.util.List<WorkflowTransition> findOrderedByWorkflowId(@Param("workflowId") UUID workflowId);
}
