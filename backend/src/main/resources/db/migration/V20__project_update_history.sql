ALTER TABLE activity_events
    DROP CONSTRAINT activity_events_object_check,
    ADD CONSTRAINT activity_events_object_check CHECK (
        (event_type IN ('PROJECT_CREATED', 'PROJECT_UPDATED') AND task_id IS NULL AND object_id = project_id)
        OR (event_type IN ('TASK_CREATED', 'TASK_UPDATED', 'TASK_MOVED', 'TASK_DELETED') AND task_id IS NOT NULL AND object_id = task_id)
        OR (event_type IN ('COMMENT_ADDED', 'COMMENT_UPDATED', 'COMMENT_DELETED') AND task_id IS NOT NULL)
        OR (event_type IN ('ROLE_CREATED', 'ROLE_UPDATED', 'ROLE_DELETED', 'MEMBER_ROLE_CHANGED', 'MEMBER_JOINED', 'MEMBER_REMOVED', 'WORKFLOW_UPDATED') AND task_id IS NULL)
    );
