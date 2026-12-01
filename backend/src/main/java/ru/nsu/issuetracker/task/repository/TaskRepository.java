package ru.nsu.issuetracker.task.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.nsu.issuetracker.task.entity.Task;

public interface TaskRepository extends JpaRepository<Task, UUID> {
    Optional<Task> findByIdAndProjectId(UUID id, UUID projectId);
}
