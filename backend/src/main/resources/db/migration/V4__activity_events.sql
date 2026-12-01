CREATE TABLE activity_events (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL,
    actor_id uuid NOT NULL,
    actor_name varchar(120) NOT NULL CHECK (length(trim(actor_name)) > 0),
    event_type varchar(40) NOT NULL CHECK (event_type IN ('PROJECT_CREATED', 'TASK_CREATED', 'TASK_MOVED')),
    object_id uuid NOT NULL,
    object_name varchar(200) NOT NULL CHECK (length(trim(object_name)) > 0),
    task_id uuid,
    occurred_at timestamptz NOT NULL,
    changes jsonb NOT NULL CHECK (jsonb_typeof(changes) = 'array'),
    CHECK (
        (event_type = 'PROJECT_CREATED' AND task_id IS NULL AND object_id = project_id)
        OR (event_type IN ('TASK_CREATED', 'TASK_MOVED') AND task_id IS NOT NULL AND object_id = task_id)
    )
);

CREATE INDEX activity_events_project_time_idx ON activity_events(project_id, occurred_at, id);
CREATE INDEX activity_events_task_time_idx ON activity_events(project_id, task_id, occurred_at, id)
    WHERE task_id IS NOT NULL;
