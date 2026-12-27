-- The name a person is greeted by. No account can exist before this version, so no value has to be made up.
ALTER TABLE flow.users
    ADD COLUMN display_name text NOT NULL,
    ADD CONSTRAINT users_display_name_valid CHECK (btrim(display_name) <> '' AND char_length(display_name) <= 100);
