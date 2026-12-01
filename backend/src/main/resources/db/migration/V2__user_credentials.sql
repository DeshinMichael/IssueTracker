ALTER TABLE users
    ADD COLUMN email varchar(254),
    ADD COLUMN password_hash varchar(512),
    ADD COLUMN created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD CONSTRAINT users_email_unique UNIQUE (email),
    ADD CONSTRAINT users_email_normalized CHECK (email IS NULL OR (email = lower(trim(email)) AND length(email) > 0)),
    ADD CONSTRAINT users_credentials_pair CHECK (
        (email IS NULL AND password_hash IS NULL)
        OR (email IS NOT NULL AND password_hash IS NOT NULL AND length(password_hash) > 0)
    );
