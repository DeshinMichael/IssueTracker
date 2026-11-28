package ru.nsu.issuetracker.project.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.project.entity.ProjectRole;

public interface ProjectRoleRepository extends JpaRepository<ProjectRole, UUID> {
}
