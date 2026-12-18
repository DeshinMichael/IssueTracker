package ru.nsu.issuetracker.task.comment.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.nsu.issuetracker.task.comment.entity.Comment;
import ru.nsu.issuetracker.task.management.dto.TaskPerson;

@Repository
public class CommentRepository {
    private final JdbcTemplate jdbc;

    public CommentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Comment> list(UUID taskId, int limit, int offset) {
        return jdbc.query("""
                SELECT c.*, u.display_name
                FROM task_comments c JOIN users u ON u.id = c.author_id
                WHERE c.task_id = ? ORDER BY c.created_at, c.id LIMIT ? OFFSET ?
                """, (row, index) -> new Comment(row.getObject("id", UUID.class), taskId,
                        new TaskPerson(row.getObject("author_id", UUID.class), row.getString("display_name")),
                        row.getString("text"), row.getBoolean("is_edited"), row.getTimestamp("created_at").toInstant(),
                        row.getTimestamp("updated_at").toInstant()), taskId, limit, offset);
    }

    public long count(UUID taskId) {
        return jdbc.queryForObject("SELECT count(*) FROM task_comments WHERE task_id = ?", Long.class, taskId);
    }
}
