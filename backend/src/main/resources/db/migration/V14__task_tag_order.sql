ALTER TABLE task_tags
    DROP CONSTRAINT task_tags_task_id_name_key,
    ADD UNIQUE (task_id, name) DEFERRABLE INITIALLY DEFERRED;
