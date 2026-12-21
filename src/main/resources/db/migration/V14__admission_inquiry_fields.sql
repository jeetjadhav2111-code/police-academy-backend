ALTER TABLE inquiries DROP CONSTRAINT IF EXISTS inquiries_course_check;
ALTER TABLE inquiries RENAME COLUMN name TO full_name;
ALTER TABLE inquiries RENAME COLUMN mobile TO phone;
ALTER TABLE inquiries RENAME COLUMN course TO course_interest;
ALTER TABLE inquiries ALTER COLUMN course_interest TYPE VARCHAR(150);

ALTER TABLE inquiries ADD COLUMN age INTEGER;
ALTER TABLE inquiries ADD COLUMN city VARCHAR(150);

ALTER TABLE inquiries DROP CONSTRAINT IF EXISTS inquiries_status_check;
UPDATE inquiries SET status = 'CONTACTED' WHERE status = 'CONVERTED';
ALTER TABLE inquiries ADD CONSTRAINT inquiries_status_check
    CHECK (status IN ('NEW', 'CONTACTED', 'CLOSED'));

CREATE INDEX ix_inquiries_status_created_at ON inquiries (status, created_at DESC);
