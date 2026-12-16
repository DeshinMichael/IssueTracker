package ru.nsu.issuetracker;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserMigrationTest extends PostgresTestSupport {
    @Test
    void upgradesExistingUsersAndKeepsProjectsAndMemberships() {
        var schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
        var config = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema);
        config.target("1").load().migrate();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl() + "&currentSchema=" + schema, POSTGRES.getUsername(), POSTGRES.getPassword()));
        var user = UUID.randomUUID();
        var project = UUID.randomUUID();
        var role = UUID.randomUUID();
        jdbc.update("INSERT INTO users VALUES (?, 'Existing')", user);
        jdbc.update("INSERT INTO projects (id, name, board_type) VALUES (?, 'Existing', 'BASIC')", project);
        jdbc.update("INSERT INTO roles VALUES (?, ?, 'Creator', true)", role, project);
        jdbc.update("INSERT INTO project_members VALUES (?, ?, ?)", project, user, role);
        config.target("latest").load().migrate();
        assertThat(jdbc.queryForObject("""
                SELECT r.name FROM project_members m JOIN roles r ON r.id = m.role_id
                WHERE m.project_id = ? AND m.role_id = ? AND r.is_system AND r.has_all_permissions
                    AND m.joined_at IS NOT NULL
                """, String.class, project, role)).isEqualTo("Администратор");
        assertThat(jdbc.queryForObject("""
                SELECT name FROM roles WHERE project_id = ? AND is_system AND NOT has_all_permissions
                """, String.class, project)).isEqualTo("Участник");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM activity_events", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT display_name FROM users WHERE id = ?", String.class, user))
                .isEqualTo("Existing");
        assertThat(jdbc.queryForObject("SELECT email FROM users WHERE id = ?", String.class, user)).isNull();
        assertThat(jdbc.queryForObject("SELECT created_at IS NOT NULL FROM users WHERE id = ?", Boolean.class, user))
                .isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM project_members WHERE project_id = ? AND user_id = ?",
                Long.class, project, user)).isEqualTo(1);
        jdbc.update("INSERT INTO users (id, display_name, email, password_hash) VALUES (?, 'New', 'new@example.com', 'hash')",
                UUID.randomUUID());
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users (id, display_name, email, password_hash) VALUES (?, 'Duplicate', 'new@example.com', 'hash')",
                UUID.randomUUID())).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE users SET email = 'missing@example.com' WHERE id = ?", user))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
