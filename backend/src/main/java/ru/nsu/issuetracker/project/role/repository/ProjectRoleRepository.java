package ru.nsu.issuetracker.project.role.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public interface ProjectRoleRepository extends JpaRepository<ProjectRole, UUID> {
    Optional<ProjectRole> findByProjectIdAndId(UUID projectId, UUID id);

    List<ProjectRole> findByProjectIdOrderByName(UUID projectId);
}
