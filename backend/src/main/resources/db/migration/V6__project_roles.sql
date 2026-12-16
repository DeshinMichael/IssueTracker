ALTER TABLE roles
    ADD COLUMN description varchar(500),
    ADD COLUMN is_system boolean NOT NULL DEFAULT false;

UPDATE roles SET name = 'Администратор', is_system = true WHERE has_all_permissions;

INSERT INTO roles (id, project_id, name, is_system)
SELECT gen_random_uuid(), id, 'Участник', true FROM projects;

ALTER TABLE roles DROP CONSTRAINT roles_project_id_name_key;
CREATE UNIQUE INDEX roles_project_name_idx ON roles (project_id, lower(name));

ALTER TABLE project_members ADD COLUMN joined_at timestamptz;
UPDATE project_members m SET joined_at = p.created_at FROM projects p WHERE m.project_id = p.id;
ALTER TABLE project_members ALTER COLUMN joined_at SET NOT NULL,
    ALTER COLUMN joined_at SET DEFAULT CURRENT_TIMESTAMP;
