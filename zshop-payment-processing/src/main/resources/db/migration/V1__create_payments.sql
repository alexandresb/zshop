CREATE SEQUENCE payments_seq
    START WITH 1
    INCREMENT BY 1;


CREATE TABLE payments (
      id BIGINT PRIMARY KEY,
      checkout_id UUID NOT NULL,
      amount NUMERIC(19, 2) NOT NULL,
      status VARCHAR(50) NOT NULL,
      provider_reference VARCHAR(255) NOT NULL,
      redirect_url VARCHAR(2048),
      failure_reason VARCHAR(1024),
      created_at TIMESTAMP WITH TIME ZONE NOT NULL,
      updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
      version BIGINT NOT NULL DEFAULT 0,

      CONSTRAINT uk_payments_checkout_id
          UNIQUE (checkout_id),

      CONSTRAINT chk_payments_amount_positive
          CHECK (amount > 0)
);