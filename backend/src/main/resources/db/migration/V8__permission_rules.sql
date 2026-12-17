CREATE TABLE permission_rules (
    role_id uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    action text NOT NULL,
    scope_type text NOT NULL CHECK (scope_type IN ('PROJECT', 'COLUMN', 'TASK', 'TRANSITION')),
    scope_id uuid NOT NULL,
    user_restrictions uuid[] NOT NULL DEFAULT '{}',
    PRIMARY KEY (role_id, action, scope_type, scope_id)
);

ALTER TABLE activity_events
    DROP CONSTRAINT activity_events_object_check,
    ADD CONSTRAINT activity_events_object_check CHECK (
        (event_type = 'PROJECT_CREATED' AND task_id IS NULL AND object_id = project_id)
        OR (event_type IN ('TASK_CREATED', 'TASK_MOVED') AND task_id IS NOT NULL AND object_id = task_id)
        OR (event_type IN ('ROLE_CREATED', 'ROLE_UPDATED', 'MEMBER_ROLE_CHANGED') AND task_id IS NULL)
    );
