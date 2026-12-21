CREATE TABLE syllabus_items (
                                id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                course VARCHAR(10) NOT NULL CHECK (course IN ('GROUND', 'TECHNICAL')),
                                title VARCHAR(150) NOT NULL,
                                content VARCHAR(2000) NOT NULL,
                                sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE gallery_photos (
                                id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                caption VARCHAR(150) NOT NULL DEFAULT '',
                                content_type VARCHAR(20) NOT NULL,
                                data BYTEA NOT NULL,
                                created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);