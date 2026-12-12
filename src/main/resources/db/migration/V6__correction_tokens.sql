CREATE TABLE correction_tokens (
                                   id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                   registration_id BIGINT NOT NULL REFERENCES existing_student_registrations (id),
                                   token_hash VARCHAR(64) NOT NULL UNIQUE,
                                   created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                   expires_at TIMESTAMPTZ NOT NULL,
                                   used_at TIMESTAMPTZ
);