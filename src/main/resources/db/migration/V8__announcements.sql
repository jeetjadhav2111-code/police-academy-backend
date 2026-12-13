CREATE TABLE announcements (
                               id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                               title VARCHAR(150) NOT NULL,
                               message VARCHAR(2000) NOT NULL,
                               audience VARCHAR(10) NOT NULL CHECK (audience IN ('ALL', 'GROUND', 'TECHNICAL', 'BATCH')),
                               batch_id BIGINT REFERENCES batches (id),
                               status VARCHAR(10) NOT NULL DEFAULT 'PUBLISHED' CHECK (status IN ('PUBLISHED', 'ARCHIVED')),
                               created_by BIGINT NOT NULL REFERENCES users (id),
                               published_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                               CHECK ((audience = 'BATCH') = (batch_id IS NOT NULL))
);