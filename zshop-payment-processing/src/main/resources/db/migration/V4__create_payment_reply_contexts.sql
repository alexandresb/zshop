
CREATE TABLE payment_reply_contexts (
    payment_id BIGINT PRIMARY KEY REFERENCES payments(id),
    reply_channel VARCHAR(255) NOT NULL,
    reply_headers JSONB NOT NULL,
    reply_enqueued BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0
);
