CREATE TABLE attendance_sessions (
                                     id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                     batch_id BIGINT NOT NULL REFERENCES batches (id),
                                     session_date DATE NOT NULL,
                                     session_name VARCHAR(30) NOT NULL,
                                     submitted_by BIGINT NOT NULL REFERENCES users (id),
                                     submitted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                     UNIQUE (batch_id, session_date, session_name)
);

CREATE TABLE attendance_records (
                                    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                    session_id BIGINT NOT NULL REFERENCES attendance_sessions (id),
                                    student_id BIGINT NOT NULL REFERENCES students (id),
                                    status VARCHAR(10) NOT NULL CHECK (status IN ('PRESENT', 'ABSENT', 'LATE', 'LEAVE')),
                                    UNIQUE (session_id, student_id)
);

CREATE TABLE attendance_audit (
                                  id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                  record_id BIGINT NOT NULL REFERENCES attendance_records (id),
                                  old_status VARCHAR(10) NOT NULL,
                                  new_status VARCHAR(10) NOT NULL,
                                  changed_by BIGINT NOT NULL REFERENCES users (id),
                                  changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                  reason TEXT NOT NULL
);
