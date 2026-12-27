-- Identity: who owns the data. The credential is kept apart from the account.
CREATE TABLE flow.users (
    id         uuid        NOT NULL,
    email      text        NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT users_pk PRIMARY KEY (id),
    CONSTRAINT users_email_unique UNIQUE (email),
    CONSTRAINT users_email_normalized CHECK (email = lower(btrim(email)) AND email <> '')
);

CREATE TABLE flow.password_credentials (
    user_id       uuid        NOT NULL,
    password_hash text        NOT NULL,
    updated_at    timestamptz NOT NULL,
    CONSTRAINT password_credentials_pk PRIMARY KEY (user_id),
    CONSTRAINT password_credentials_user_fk FOREIGN KEY (user_id) REFERENCES flow.users (id)
);
