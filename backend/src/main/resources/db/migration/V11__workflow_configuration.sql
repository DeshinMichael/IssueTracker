ALTER TABLE activity_events
    DROP CONSTRAINT activity_events_object_check,
    ADD CONSTRAINT activity_events_object_check CHECK (
        (event_type = 'PROJECT_CREATED' AND task_id IS NULL AND object_id = project_id)
        OR (event_type IN ('TASK_CREATED', 'TASK_MOVED') AND task_id IS NOT NULL AND object_id = task_id)
        OR (event_type IN ('ROLE_CREATED', 'ROLE_UPDATED', 'MEMBER_ROLE_CHANGED', 'MEMBER_JOINED', 'WORKFLOW_UPDATED') AND task_id IS NULL)
    );

ALTER TABLE workflow_columns
    DROP CONSTRAINT workflow_columns_workflow_id_position_key,
    ADD UNIQUE (workflow_id, position) DEFERRABLE INITIALLY DEFERRED;

ALTER TABLE transitions ADD CHECK (source_id <> target_id);
