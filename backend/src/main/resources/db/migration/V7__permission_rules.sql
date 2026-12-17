CREATE TABLE permission_rules (
    role_id uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    action text NOT NULL,
    scope_type text NOT NULL CHECK (scope_type IN ('PROJECT', 'COLUMN', 'TASK', 'TRANSITION')),
    scope_id uuid NOT NULL,
    user_restrictions uuid[] NOT NULL DEFAULT '{}',
    PRIMARY KEY (role_id, action, scope_type, scope_id)
);
