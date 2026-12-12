CREATE TABLE users (
                       id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                       email VARCHAR(255) NOT NULL,
                       password_hash VARCHAR(100),
                       enabled BOOLEAN NOT NULL DEFAULT FALSE,
                       created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE roles (
                       id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                       name VARCHAR(20) NOT NULL UNIQUE
);
INSERT INTO roles (name) VALUES ('ADMIN'), ('TEACHER'), ('STUDENT');

CREATE TABLE user_roles (
                            user_id BIGINT NOT NULL REFERENCES users (id),
                            role_id BIGINT NOT NULL REFERENCES roles (id),
                            PRIMARY KEY (user_id, role_id)
);

CREATE TABLE students (
                          id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                          user_id BIGINT UNIQUE REFERENCES users (id),
                          student_code VARCHAR(30) UNIQUE,
                          full_name VARCHAR(150) NOT NULL,
                          date_of_birth DATE NOT NULL,
                          mobile VARCHAR(15) NOT NULL,
                          email VARCHAR(255),
                          address TEXT,
                          photo_key VARCHAR(255),
                          guardian_name VARCHAR(150),
                          emergency_contact VARCHAR(15),
                          original_admission_date DATE,
                          created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_students_mobile ON students (mobile);
CREATE INDEX ix_students_name_dob ON students (lower(full_name), date_of_birth);

CREATE TABLE courses (
                         id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                         name VARCHAR(150) NOT NULL,
                         category VARCHAR(10) NOT NULL CHECK (category IN ('GROUND', 'TECHNICAL')),
                         UNIQUE (id, category)
);

CREATE TABLE batches (
                         id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                         name VARCHAR(30) NOT NULL UNIQUE,
                         course_id BIGINT NOT NULL,
                         category VARCHAR(10) NOT NULL,
                         start_date DATE NOT NULL,
                         end_date DATE CHECK (end_date >= start_date),
                         capacity INTEGER NOT NULL CHECK (capacity > 0),
                         status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                             CHECK (status IN ('UPCOMING', 'ACTIVE', 'INACTIVE')),
                         FOREIGN KEY (course_id, category) REFERENCES courses (id, category),
                         UNIQUE (id, category)
);

CREATE TABLE enrollments (
                             id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                             student_id BIGINT NOT NULL REFERENCES students (id),
                             batch_id BIGINT NOT NULL,
                             category VARCHAR(10) NOT NULL,
                             start_date DATE NOT NULL,
                             end_date DATE CHECK (end_date >= start_date),
                             status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                                 CHECK (status IN ('ACTIVE', 'TRANSFERRED', 'COMPLETED', 'DISCONTINUED')),
                             FOREIGN KEY (batch_id, category) REFERENCES batches (id, category)
);
CREATE UNIQUE INDEX ux_active_enrollment
    ON enrollments (student_id, category) WHERE status = 'ACTIVE';
CREATE INDEX ix_enrollments_batch ON enrollments (batch_id);