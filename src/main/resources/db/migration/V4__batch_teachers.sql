CREATE TABLE batch_teachers (
                                batch_id BIGINT NOT NULL REFERENCES batches (id),
                                user_id BIGINT NOT NULL REFERENCES users (id),
                                PRIMARY KEY (batch_id, user_id)
);
