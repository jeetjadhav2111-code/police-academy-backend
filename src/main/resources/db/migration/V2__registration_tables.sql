CREATE TABLE existing_student_registrations (
                                                id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                                full_name VARCHAR(150) NOT NULL,
                                                date_of_birth DATE NOT NULL,
                                                mobile VARCHAR(15) NOT NULL,
                                                mobile_verified BOOLEAN NOT NULL DEFAULT FALSE,
                                                email VARCHAR(255) NOT NULL,
                                                address TEXT NOT NULL,
                                                photo_key VARCHAR(255),
                                                previous_student_code VARCHAR(30),
                                                original_admission_date DATE NOT NULL,
                                                admission_category VARCHAR(10) NOT NULL
                                                    CHECK (admission_category IN ('GROUND', 'TECHNICAL', 'BOTH')),
                                                previous_course VARCHAR(150),
                                                previous_batch VARCHAR(30),
                                                enrollment_status VARCHAR(30),
                                                guardian_name VARCHAR(150),
                                                emergency_contact VARCHAR(15) NOT NULL,
                                                receipt_key VARCHAR(255),
                                                declaration_accepted BOOLEAN NOT NULL CHECK (declaration_accepted),
                                                status VARCHAR(25) NOT NULL DEFAULT 'PENDING_VERIFICATION'
                                                    CHECK (status IN ('PENDING_VERIFICATION', 'CORRECTION_REQUESTED',
                                                                      'APPROVED', 'REJECTED')),
                                                student_id BIGINT REFERENCES students (id),
                                                submitted_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_registrations_status
    ON existing_student_registrations (status, submitted_at);

CREATE TABLE registration_status_history (
                                             id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                             registration_id BIGINT NOT NULL
                                                 REFERENCES existing_student_registrations (id),
                                             status VARCHAR(25) NOT NULL,
                                             remarks TEXT,
                                             changed_by BIGINT REFERENCES users (id),
                                             changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);