package ru.nsu.issuetracker.workflow.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.nsu.issuetracker.project.api.WorkflowScopes;
import ru.nsu.issuetracker.workflow.entity.Workflow;

public interface WorkflowRepository extends JpaRepository<Workflow, UUID>, WorkflowScopes {
    Optional<Workflow> findByProjectId(UUID projectId);

    @Override
    @Query("""
            select count(c) > 0 from WorkflowColumn c join Workflow w on w.id = c.workflowId
            where w.projectId = :projectId and c.id = :columnId
            """)
    boolean containsColumn(@Param("projectId") UUID projectId, @Param("columnId") UUID columnId);

    @Override
    @Query("select count(w) > 0 from Workflow w where w.projectId = :projectId and w.startColumnId = :columnId")
    boolean isInitialColumn(@Param("projectId") UUID projectId, @Param("columnId") UUID columnId);

    @Override
    @Query("""
            select t.sourceId from WorkflowTransition t join Workflow w on w.id = t.workflowId
            where w.projectId = :projectId and t.id = :transitionId
            """)
    Optional<UUID> transitionSource(@Param("projectId") UUID projectId, @Param("transitionId") UUID transitionId);
}
