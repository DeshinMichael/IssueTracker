ALTER TABLE tasks
    DROP CONSTRAINT tasks_column_id_position_key,
    ADD CONSTRAINT tasks_column_id_position_key UNIQUE (column_id, position) DEFERRABLE INITIALLY IMMEDIATE;

WITH ordered AS (
    SELECT id, row_number() OVER (PARTITION BY column_id ORDER BY position) - 1 AS position
    FROM tasks
)
UPDATE tasks t SET position = ordered.position, updated_at = now()
FROM ordered WHERE t.id = ordered.id AND t.position <> ordered.position;
