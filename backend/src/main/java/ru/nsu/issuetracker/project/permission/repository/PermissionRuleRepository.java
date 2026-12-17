package ru.nsu.issuetracker.project.permission.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.project.permission.entity.PermissionRule;

@Repository
public class PermissionRuleRepository {
    private final JdbcTemplate jdbc;

    public PermissionRuleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<PermissionRule> findByRole(UUID roleId) {
        return jdbc.query("""
                SELECT action, scope_type, scope_id, user_restrictions FROM permission_rules
                WHERE role_id = ? ORDER BY action, scope_type, scope_id
                """, (row, index) -> new PermissionRule(ProjectAction.valueOf(row.getString(1)),
                ScopeKind.valueOf(row.getString(2)), row.getObject(3, UUID.class),
                List.of((UUID[]) row.getArray(4).getArray())), roleId);
    }

    public Optional<UUID> taskColumn(UUID projectId, UUID taskId) {
        return jdbc.queryForList("SELECT column_id FROM tasks WHERE project_id = ? AND id = ?",
                UUID.class, projectId, taskId).stream().findFirst();
    }

    public void replace(UUID roleId, List<PermissionRule> rules) {
        jdbc.update("DELETE FROM permission_rules WHERE role_id = ?", roleId);
        if (rules.isEmpty()) {
            return;
        }
        jdbc.batchUpdate("""
                INSERT INTO permission_rules (role_id, action, scope_type, scope_id, user_restrictions)
                VALUES (?, ?, ?, ?, ?)
                """, rules, rules.size(), (statement, rule) -> {
            statement.setObject(1, roleId);
            statement.setString(2, rule.action().name());
            statement.setString(3, rule.scopeType().name());
            statement.setObject(4, rule.scopeId());
            statement.setArray(5, statement.getConnection().createArrayOf("uuid", rule.userRestrictions().toArray()));
        });
    }
}
