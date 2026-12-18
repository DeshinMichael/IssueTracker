ALTER TABLE activity_events
    DROP CONSTRAINT activity_events_object_check,
    ADD CONSTRAINT activity_events_object_check CHECK (
        (event_type = 'PROJECT_CREATED' AND task_id IS NULL AND object_id = project_id)
        OR (event_type IN ('TASK_CREATED', 'TASK_UPDATED', 'TASK_MOVED') AND task_id IS NOT NULL AND object_id = task_id)
        OR (event_type IN ('ROLE_CREATED', 'ROLE_UPDATED', 'MEMBER_ROLE_CHANGED', 'MEMBER_JOINED', 'WORKFLOW_UPDATED') AND task_id IS NULL)
    );

ALTER TABLE task_assignees
    DROP CONSTRAINT task_assignees_task_id_user_id_key,
    ADD UNIQUE (task_id, user_id) DEFERRABLE INITIALLY DEFERRED;
