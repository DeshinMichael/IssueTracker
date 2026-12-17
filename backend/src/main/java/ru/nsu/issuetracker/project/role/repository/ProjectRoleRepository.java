package ru.nsu.issuetracker.project.role.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public interface ProjectRoleRepository extends JpaRepository<ProjectRole, UUID> {
    @Query("select count(r) > 0 from ProjectRole r where r.projectId = :projectId and lower(r.name) = lower(:name)")
    boolean nameExists(UUID projectId, String name);

    @Query("""
            select count(r) > 0 from ProjectRole r
            where r.projectId = :projectId and r.id <> :id and lower(r.name) = lower(:name)
            """)
    boolean otherNameExists(UUID projectId, UUID id, String name);

    Optional<ProjectRole> findByProjectIdAndId(UUID projectId, UUID id);

    Optional<ProjectRole> findByProjectIdAndIsSystemTrueAndHasAllPermissionsFalse(UUID projectId);

    List<ProjectRole> findByProjectIdOrderByName(UUID projectId);
}
