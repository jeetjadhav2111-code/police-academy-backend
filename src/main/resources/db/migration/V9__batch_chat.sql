CREATE TABLE chat_messages (
                               id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                               batch_id BIGINT NOT NULL REFERENCES batches (id),
                               sender_id BIGINT NOT NULL REFERENCES users (id),
                               message VARCHAR(1000) NOT NULL,
                               sent_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_chat_batch ON chat_messages (batch_id, id);