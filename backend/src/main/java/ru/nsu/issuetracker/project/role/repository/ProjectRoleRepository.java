package ru.nsu.issuetracker.project.role.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.project.role.entity.ProjectRole;

public interface ProjectRoleRepository extends JpaRepository<ProjectRole, UUID> {
    List<ProjectRole> findByProjectIdOrderByName(UUID projectId);
}
