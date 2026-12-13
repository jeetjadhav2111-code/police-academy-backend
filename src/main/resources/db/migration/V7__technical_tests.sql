CREATE TABLE technical_tests (
                                 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                 batch_id BIGINT NOT NULL,
                                 category VARCHAR(10) NOT NULL DEFAULT 'TECHNICAL' CHECK (category = 'TECHNICAL'),
                                 name VARCHAR(150) NOT NULL,
                                 subject VARCHAR(100) NOT NULL,
                                 test_date DATE NOT NULL,
                                 max_marks NUMERIC(6,2) NOT NULL CHECK (max_marks > 0),
                                 passing_marks NUMERIC(6,2) NOT NULL CHECK (passing_marks >= 0 AND passing_marks <= max_marks),
                                 instructions TEXT,
                                 status VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'PUBLISHED')),
                                 created_by BIGINT NOT NULL REFERENCES users (id),
                                 FOREIGN KEY (batch_id, category) REFERENCES batches (id, category)
);

CREATE TABLE test_marks (
                            id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                            test_id BIGINT NOT NULL REFERENCES technical_tests (id),
                            student_id BIGINT NOT NULL REFERENCES students (id),
                            marks NUMERIC(6,2) NOT NULL CHECK (marks >= 0),
                            evaluated_by BIGINT NOT NULL REFERENCES users (id),
                            evaluated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                            UNIQUE (test_id, student_id)
);

CREATE TABLE test_mark_audit (
                                 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                 test_id BIGINT NOT NULL REFERENCES technical_tests (id),
                                 student_id BIGINT NOT NULL REFERENCES students (id),
                                 old_marks NUMERIC(6,2),
                                 new_marks NUMERIC(6,2) NOT NULL,
                                 reason TEXT NOT NULL,
                                 changed_by BIGINT NOT NULL REFERENCES users (id),
                                 changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);