ALTER TABLE activity_events
    DROP CONSTRAINT activity_events_event_type_check,
    DROP CONSTRAINT activity_events_check,
    ADD CONSTRAINT activity_events_object_check CHECK (
        (event_type = 'PROJECT_CREATED' AND task_id IS NULL AND object_id = project_id)
        OR (event_type IN ('TASK_CREATED', 'TASK_MOVED') AND task_id IS NOT NULL AND object_id = task_id)
        OR (event_type IN ('ROLE_CREATED', 'MEMBER_ROLE_CHANGED') AND task_id IS NULL)
    );
