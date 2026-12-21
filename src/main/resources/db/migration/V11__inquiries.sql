CREATE TABLE inquiries (
                           id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           name VARCHAR(150) NOT NULL,
                           mobile VARCHAR(15) NOT NULL,
                           email VARCHAR(255),
                           course VARCHAR(10) NOT NULL CHECK (course IN ('GROUND', 'TECHNICAL', 'BOTH')),
                           message VARCHAR(1000),
                           status VARCHAR(10) NOT NULL DEFAULT 'NEW'
                               CHECK (status IN ('NEW', 'CONTACTED', 'CONVERTED', 'CLOSED')),
                           remarks VARCHAR(1000),
                           created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);