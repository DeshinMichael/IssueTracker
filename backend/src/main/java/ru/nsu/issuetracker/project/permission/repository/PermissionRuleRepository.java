package ru.nsu.issuetracker.project.permission.repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.nsu.issuetracker.project.api.PermissionScope;
import ru.nsu.issuetracker.project.api.ProjectAction;
import ru.nsu.issuetracker.project.api.ScopeKind;
import ru.nsu.issuetracker.project.api.WorkflowPermissions.TransitionRestriction;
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
                """, (row, index) -> readRule(row), roleId);
    }

    public List<TransitionRestriction> transitionRestrictions(UUID projectId) {
        return jdbc.query("""
                SELECT p.role_id, p.scope_id, p.user_restrictions
                FROM permission_rules p JOIN roles r ON r.id = p.role_id
                WHERE r.project_id = ? AND p.action = 'MOVE_TASK' AND p.scope_type = 'TRANSITION'
                    AND cardinality(p.user_restrictions) > 0
                ORDER BY p.role_id, p.scope_id
                """, (row, index) -> new TransitionRestriction(row.getObject(1, UUID.class),
                row.getObject(2, UUID.class), List.of((UUID[]) row.getArray(3).getArray())), projectId);
    }

    public Map<UUID, List<PermissionRule>> findByProject(UUID projectId) {
        var result = new LinkedHashMap<UUID, List<PermissionRule>>();
        jdbc.query("""
                SELECT p.action, p.scope_type, p.scope_id, p.user_restrictions, p.role_id
                FROM permission_rules p JOIN roles r ON r.id = p.role_id
                WHERE r.project_id = ? ORDER BY p.role_id, p.action, p.scope_type, p.scope_id
                """, row -> {
            var roleId = row.getObject(5, UUID.class);
            result.computeIfAbsent(roleId, key -> new ArrayList<>()).add(readRule(row));
        }, projectId);
        return result;
    }

    private PermissionRule readRule(java.sql.ResultSet row) throws java.sql.SQLException {
        return new PermissionRule(ProjectAction.valueOf(row.getString(1)), ScopeKind.valueOf(row.getString(2)),
                row.getObject(3, UUID.class), List.of((UUID[]) row.getArray(4).getArray()));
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

    public void removeMemberRestrictions(UUID projectId, UUID userId) {
        jdbc.update("""
                DELETE FROM permission_rules p USING roles r
                WHERE p.role_id = r.id AND r.project_id = ? AND p.user_restrictions = ARRAY[?]::uuid[]
                """, projectId, userId);
        jdbc.update("""
                UPDATE permission_rules p SET user_restrictions = array_remove(p.user_restrictions, ?)
                FROM roles r WHERE p.role_id = r.id AND r.project_id = ? AND ? = ANY(p.user_restrictions)
                """, userId, projectId, userId);
    }

    public void removeScope(PermissionScope scope) {
        jdbc.update("""
                DELETE FROM permission_rules p USING roles r
                WHERE p.role_id = r.id AND r.project_id = ? AND p.scope_type = ? AND p.scope_id = ?
                """, scope.projectId(), scope.kind().name(), scope.resourceId());
    }

    public void removeCreationRules(UUID projectId, UUID previousStart) {
        jdbc.update("""
                DELETE FROM permission_rules p USING roles r
                WHERE p.role_id = r.id AND r.project_id = ? AND p.scope_type = 'COLUMN'
                    AND p.scope_id = ? AND p.action = 'CREATE_TASK'
                """, projectId, previousStart);
    }
}
