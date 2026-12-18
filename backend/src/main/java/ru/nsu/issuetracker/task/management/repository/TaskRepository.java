package ru.nsu.issuetracker.task.management.repository;

import java.util.Optional;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.nsu.issuetracker.task.management.entity.Task;

public interface TaskRepository extends JpaRepository<Task, UUID> {
    @Modifying
    @Query(value = "SET CONSTRAINTS tasks_column_id_position_key DEFERRED", nativeQuery = true)
    void deferPositionCheck();

    boolean existsByProjectIdAndColumnId(UUID projectId, UUID columnId);

    @Query("""
            select t from Task t join fetch t.assignees
            where t.projectId = :projectId and exists
            (select 1 from Task assigned join assigned.assignees a where assigned.id = t.id and a.userId = :userId)
            """)
    List<Task> assignedTo(UUID projectId, UUID userId);

    List<Task> findByProjectIdAndColumnIdOrderByPosition(UUID projectId, UUID columnId);

    Optional<Task> findByIdAndProjectId(UUID id, UUID projectId);

    @Query("select coalesce(max(t.position), -1) + 1 from Task t where t.columnId = :columnId")
    int nextPosition(@Param("columnId") UUID columnId);

    @Query("""
            select t from Task t join WorkflowColumn c on c.id = t.columnId
            where t.projectId = :projectId order by c.position, t.position, t.createdAt, t.id
            """)
    List<Task> findForBoard(@Param("projectId") UUID projectId);

    @Query("""
            select t.id as taskId, a.userId as userId, u.displayName as name
            from Task t join t.assignees a join User u on u.id = a.userId
            where t.id in :taskIds order by t.id, index(a)
            """)
    List<AssigneeRow> assignees(@Param("taskIds") Collection<UUID> taskIds);

    @Query("""
            select t.id as taskId, tag as name from Task t join t.tags tag
            where t.id in :taskIds order by t.id, index(tag)
            """)
    List<TagRow> tags(@Param("taskIds") Collection<UUID> taskIds);

    interface AssigneeRow {
        UUID getTaskId();
        UUID getUserId();
        String getName();
    }

    interface TagRow {
        UUID getTaskId();
        String getName();
    }
}
