CREATE TABLE activation_tokens (
                                   id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                   user_id BIGINT NOT NULL REFERENCES users (id),
                                   token_hash VARCHAR(64) NOT NULL UNIQUE,
                                   expires_at TIMESTAMPTZ NOT NULL,
                                   used_at TIMESTAMPTZ,
                                   created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);