ALTER TABLE workflows ADD CONSTRAINT workflows_id_project_unique UNIQUE (id, project_id);

CREATE TABLE tasks (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects(id),
    workflow_id uuid NOT NULL,
    column_id uuid NOT NULL,
    creator_id uuid NOT NULL REFERENCES users(id),
    title varchar(200) NOT NULL CHECK (length(trim(title)) > 0),
    description varchar(5000),
    priority varchar(20) NOT NULL CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'CRITICAL')),
    due_date timestamptz,
    position integer NOT NULL CHECK (position >= 0),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    UNIQUE (id, project_id),
    UNIQUE (column_id, position),
    FOREIGN KEY (workflow_id, project_id) REFERENCES workflows(id, project_id),
    FOREIGN KEY (column_id, workflow_id) REFERENCES workflow_columns(id, workflow_id)
);

CREATE INDEX tasks_project_idx ON tasks(project_id);

CREATE TABLE task_assignees (
    task_id uuid NOT NULL,
    project_id uuid NOT NULL,
    user_id uuid NOT NULL,
    position integer NOT NULL CHECK (position >= 0),
    PRIMARY KEY (task_id, position),
    UNIQUE (task_id, user_id),
    FOREIGN KEY (task_id, project_id) REFERENCES tasks(id, project_id) ON DELETE CASCADE,
    FOREIGN KEY (project_id, user_id) REFERENCES project_members(project_id, user_id)
);

CREATE TABLE task_tags (
    task_id uuid NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    name varchar(30) NOT NULL CHECK (name = trim(name) AND length(name) > 0),
    position integer NOT NULL CHECK (position >= 0),
    PRIMARY KEY (task_id, position),
    UNIQUE (task_id, name)
);
