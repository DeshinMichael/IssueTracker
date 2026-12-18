CREATE TABLE project_tags (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    name varchar(30) NOT NULL CHECK (name = trim(name) AND length(name) > 0),
    color varchar(7) NOT NULL DEFAULT ('#' || upper(substr(md5(gen_random_uuid()::text), 1, 6))),
    UNIQUE (project_id, name)
);

INSERT INTO project_tags (project_id, name)
SELECT DISTINCT t.project_id, tag.name
FROM task_tags tag JOIN tasks t ON t.id = tag.task_id;
