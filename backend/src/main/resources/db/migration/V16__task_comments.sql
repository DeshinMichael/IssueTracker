CREATE TABLE task_comments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id uuid NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    author_id uuid NOT NULL REFERENCES users(id),
    text varchar(5000) NOT NULL CHECK (length(trim(text)) > 0),
    is_edited boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT statement_timestamp(),
    updated_at timestamptz NOT NULL DEFAULT statement_timestamp()
);

CREATE INDEX task_comments_order_idx ON task_comments(task_id, created_at, id);

ALTER TABLE activity_events
    ALTER COLUMN object_name TYPE varchar(5000),
    DROP CONSTRAINT activity_events_object_check,
    ADD CONSTRAINT activity_events_object_check CHECK (
        (event_type = 'PROJECT_CREATED' AND task_id IS NULL AND object_id = project_id)
        OR (event_type IN ('TASK_CREATED', 'TASK_UPDATED', 'TASK_MOVED') AND task_id IS NOT NULL AND object_id = task_id)
        OR (event_type IN ('COMMENT_ADDED', 'COMMENT_UPDATED', 'COMMENT_DELETED') AND task_id IS NOT NULL)
        OR (event_type IN ('ROLE_CREATED', 'ROLE_UPDATED', 'MEMBER_ROLE_CHANGED', 'MEMBER_JOINED', 'WORKFLOW_UPDATED') AND task_id IS NULL)
    );
