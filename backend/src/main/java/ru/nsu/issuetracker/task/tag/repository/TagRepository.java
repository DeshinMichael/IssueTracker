package ru.nsu.issuetracker.task.tag.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.nsu.issuetracker.task.tag.entity.Tag;

@Repository
public class TagRepository {
    private final JdbcTemplate jdbc;

    public TagRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Tag> findByProjectIdOrderByNameAsc(UUID projectId) {
        return jdbc.query("SELECT name, color FROM project_tags WHERE project_id = ? ORDER BY name",
                (row, index) -> new Tag(row.getString("name"), row.getString("color")), projectId);
    }

    public void addMissing(UUID projectId, List<String> names) {
        jdbc.batchUpdate("""
                INSERT INTO project_tags (project_id, name) VALUES (?, ?)
                ON CONFLICT (project_id, name) DO NOTHING
                """, names, names.size(), (statement, name) -> {
            statement.setObject(1, projectId);
            statement.setString(2, name);
        });
    }
}
