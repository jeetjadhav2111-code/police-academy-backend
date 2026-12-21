DROP TABLE gallery_photos;
CREATE TABLE gallery_photos (
                                id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                caption VARCHAR(150) NOT NULL DEFAULT '',
                                image_url VARCHAR(500) NOT NULL,
                                public_id VARCHAR(200) NOT NULL,
                                created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);