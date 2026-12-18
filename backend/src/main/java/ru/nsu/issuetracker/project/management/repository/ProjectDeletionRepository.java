package ru.nsu.issuetracker.project.management.repository;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProjectDeletionRepository {
    private final JdbcTemplate jdbc;

    public ProjectDeletionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void deleteContents(UUID projectId) {
        jdbc.update("DELETE FROM tasks WHERE project_id = ?", projectId);
        jdbc.update("DELETE FROM transitions WHERE workflow_id IN (SELECT id FROM workflows WHERE project_id = ?)", projectId);
        jdbc.update("DELETE FROM workflow_columns WHERE workflow_id IN (SELECT id FROM workflows WHERE project_id = ?)", projectId);
        jdbc.update("DELETE FROM workflows WHERE project_id = ?", projectId);
        jdbc.update("DELETE FROM project_invitations WHERE project_id = ?", projectId);
        jdbc.update("DELETE FROM project_members WHERE project_id = ?", projectId);
        jdbc.update("DELETE FROM roles WHERE project_id = ?", projectId);
        jdbc.update("DELETE FROM activity_events WHERE project_id = ?", projectId);
    }
}
