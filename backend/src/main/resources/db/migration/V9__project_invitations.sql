CREATE TABLE project_invitations (
    id uuid PRIMARY KEY,
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    invitee_id uuid NOT NULL REFERENCES users(id),
    initiator_id uuid NOT NULL REFERENCES users(id),
    email varchar(254) NOT NULL,
    role_id uuid NOT NULL,
    role_name varchar(120) NOT NULL,
    token_hash varchar(64) NOT NULL UNIQUE,
    status varchar(16) NOT NULL CHECK (status IN ('PENDING','ACCEPTED','DECLINED','REVOKED','EXPIRED')),
    delivery_status varchar(16) NOT NULL CHECK (delivery_status IN ('PENDING','SENT','FAILED')),
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    active_role_id uuid GENERATED ALWAYS AS (CASE WHEN status = 'PENDING' THEN role_id END) STORED,
    FOREIGN KEY (active_role_id, project_id) REFERENCES roles(id, project_id)
);

CREATE UNIQUE INDEX project_invitation_pending ON project_invitations(project_id, email)
    WHERE status = 'PENDING';
CREATE INDEX invitation_inbox ON project_invitations(invitee_id, status, expires_at);
