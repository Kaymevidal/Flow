CREATE TABLE flow.tasks (
    id           uuid        NOT NULL,
    user_id      uuid        NOT NULL,
    title        text        NOT NULL,
    description  text,
    priority     text        NOT NULL,
    due_date     date,
    completed_at timestamptz,
    created_at   timestamptz NOT NULL,
    updated_at   timestamptz NOT NULL,
    version      bigint      NOT NULL,
    CONSTRAINT tasks_pk PRIMARY KEY (id),
    CONSTRAINT tasks_user_fk FOREIGN KEY (user_id) REFERENCES flow.users (id),
    CONSTRAINT tasks_title_length CHECK (btrim(title) <> '' AND char_length(title) <= 200),
    CONSTRAINT tasks_description_length CHECK (char_length(description) <= 10000),
    CONSTRAINT tasks_priority_known CHECK (priority IN ('LOW', 'NORMAL', 'HIGH'))
);

CREATE INDEX tasks_user_created_at ON flow.tasks (user_id, created_at DESC, id);

COMMENT ON COLUMN flow.tasks.completed_at IS 'Null while the task is open';
