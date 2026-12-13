CREATE TABLE demo_settings (
                               id INTEGER PRIMARY KEY CHECK (id = 1),
                               weekday VARCHAR(10) NOT NULL
);
INSERT INTO demo_settings VALUES (1, 'SUNDAY');

CREATE TABLE ground_demos (
                              id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                              batch_id BIGINT NOT NULL,
                              category VARCHAR(10) NOT NULL DEFAULT 'GROUND' CHECK (category = 'GROUND'),
                              demo_date DATE NOT NULL,
                              start_time TIME NOT NULL,
                              end_time TIME NOT NULL CHECK (end_time > start_time),
                              trainer_id BIGINT NOT NULL REFERENCES users (id),
                              topic VARCHAR(150) NOT NULL,
                              instructions VARCHAR(1000),
                              status VARCHAR(10) NOT NULL DEFAULT 'SCHEDULED'
                                  CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
                              FOREIGN KEY (batch_id, category) REFERENCES batches (id, category)
);
CREATE UNIQUE INDEX ux_demo_batch_date ON ground_demos (batch_id, demo_date)
    WHERE status <> 'CANCELLED';

CREATE TABLE demo_participation (
                                    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                    demo_id BIGINT NOT NULL REFERENCES ground_demos (id),
                                    student_id BIGINT NOT NULL REFERENCES students (id),
                                    participated BOOLEAN NOT NULL,
                                    remarks VARCHAR(500),
                                    feedback VARCHAR(500),
                                    UNIQUE (demo_id, student_id)
);