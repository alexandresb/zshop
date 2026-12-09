CREATE SCHEMA IF NOT EXISTS eventuate;

CREATE TABLE IF NOT EXISTS eventuate.received_messages (
    consumer_id VARCHAR(1000) NOT NULL,
    message_id VARCHAR(1000) NOT NULL,
    creation_time BIGINT,
    PRIMARY KEY (consumer_id, message_id)
    );