CREATE TABLE users (
    id uuid PRIMARY KEY,
    display_name varchar(120) NOT NULL CHECK (length(trim(display_name)) > 0)
);

CREATE TABLE projects (
    id uuid PRIMARY KEY,
    name varchar(120) NOT NULL CHECK (length(trim(name)) > 0),
    description varchar(2000),
    board_type varchar(20) NOT NULL CHECK (board_type = 'BASIC'),
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE workflows (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL UNIQUE REFERENCES projects(id),
    start_column_id uuid NOT NULL
);

CREATE TABLE workflow_columns (
    id uuid PRIMARY KEY,
    workflow_id uuid NOT NULL REFERENCES workflows(id),
    name varchar(120) NOT NULL CHECK (length(trim(name)) > 0),
    position integer NOT NULL CHECK (position >= 0),
    UNIQUE (workflow_id, position),
    UNIQUE (id, workflow_id)
);

ALTER TABLE workflows ADD CONSTRAINT workflow_start_column_fk
    FOREIGN KEY (start_column_id, id) REFERENCES workflow_columns(id, workflow_id)
    DEFERRABLE INITIALLY DEFERRED;

CREATE TABLE transitions (
    id uuid PRIMARY KEY,
    workflow_id uuid NOT NULL REFERENCES workflows(id),
    source_id uuid NOT NULL,
    target_id uuid NOT NULL,
    kind varchar(20) NOT NULL CHECK (kind IN ('FORWARD', 'RETURN')),
    FOREIGN KEY (source_id, workflow_id) REFERENCES workflow_columns(id, workflow_id),
    FOREIGN KEY (target_id, workflow_id) REFERENCES workflow_columns(id, workflow_id),
    UNIQUE (workflow_id, source_id, target_id)
);

CREATE TABLE roles (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects(id),
    name varchar(120) NOT NULL CHECK (length(trim(name)) > 0),
    has_all_permissions boolean NOT NULL DEFAULT false,
    UNIQUE (project_id, name),
    UNIQUE (id, project_id)
);

CREATE TABLE project_members (
    project_id uuid NOT NULL REFERENCES projects(id),
    user_id uuid NOT NULL REFERENCES users(id),
    role_id uuid NOT NULL,
    PRIMARY KEY (project_id, user_id),
    FOREIGN KEY (role_id, project_id) REFERENCES roles(id, project_id)
);

CREATE INDEX project_members_user_idx ON project_members(user_id);
