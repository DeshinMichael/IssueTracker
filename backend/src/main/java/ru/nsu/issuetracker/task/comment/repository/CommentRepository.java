package ru.nsu.issuetracker.task.comment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import ru.nsu.issuetracker.task.comment.entity.Comment;
import ru.nsu.issuetracker.task.management.dto.TaskPerson;

@Repository
public class CommentRepository {
    private static final String SELECT = """
            SELECT c.*, u.display_name
            FROM task_comments c JOIN users u ON u.id = c.author_id
            WHERE c.task_id = ?
            """;
    private static final RowMapper<Comment> MAPPER = (row, index) -> new Comment(
            row.getObject("id", UUID.class), row.getObject("task_id", UUID.class),
            new TaskPerson(row.getObject("author_id", UUID.class), row.getString("display_name")),
            row.getString("text"), row.getBoolean("is_edited"), row.getTimestamp("created_at").toInstant(),
            row.getTimestamp("updated_at").toInstant());

    private final JdbcTemplate jdbc;

    public CommentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Comment> list(UUID taskId, int limit, int offset) {
        return jdbc.query(SELECT + "ORDER BY c.created_at, c.id LIMIT ? OFFSET ?", MAPPER, taskId, limit, offset);
    }

    public long count(UUID taskId) {
        return jdbc.queryForObject("SELECT count(*) FROM task_comments WHERE task_id = ?", Long.class, taskId);
    }

    public Optional<Comment> find(UUID taskId, UUID id) {
        return jdbc.query(SELECT + "AND c.id = ?", MAPPER, taskId, id).stream().findFirst();
    }

    public Comment add(UUID taskId, UUID authorId, String text) {
        var id = jdbc.queryForObject("INSERT INTO task_comments (task_id, author_id, text) VALUES (?, ?, ?) RETURNING id",
                UUID.class, taskId, authorId, text);
        return find(taskId, id).orElseThrow();
    }

    public Comment update(UUID taskId, UUID id, String text) {
        jdbc.update("""
                UPDATE task_comments SET text = ?, is_edited = true, updated_at = statement_timestamp()
                WHERE task_id = ? AND id = ?
                """, text, taskId, id);
        return find(taskId, id).orElseThrow();
    }

    public void delete(UUID taskId, UUID id) {
        jdbc.update("DELETE FROM task_comments WHERE task_id = ? AND id = ?", taskId, id);
    }
}
