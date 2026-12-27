-- Audit: metadata only, never the content of the records. There is no foreign key to flow.users
-- because the audit module does not depend on identity.
CREATE TABLE flow.audit_entries (
    id             uuid        NOT NULL,
    occurred_at    timestamptz NOT NULL,
    user_id        uuid,
    actor_type     text        NOT NULL,
    channel        text        NOT NULL,
    operation      text        NOT NULL,
    target_type    text,
    target_id      uuid,
    outcome        text        NOT NULL,
    changed_fields text[]      NOT NULL DEFAULT '{}',
    CONSTRAINT audit_entries_pk PRIMARY KEY (id),
    CONSTRAINT audit_entries_actor_type_known CHECK (actor_type IN ('PERSON', 'AGENT', 'SYSTEM')),
    CONSTRAINT audit_entries_outcome_known CHECK (outcome IN ('SUCCESS', 'FAILURE'))
);

CREATE INDEX audit_entries_user_occurred_at ON flow.audit_entries (user_id, occurred_at DESC);

COMMENT ON COLUMN flow.audit_entries.user_id IS 'Null when an attempt matches no account';
