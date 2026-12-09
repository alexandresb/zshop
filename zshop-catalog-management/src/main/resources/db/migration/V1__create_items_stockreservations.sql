CREATE SEQUENCE items_seq
    START WITH 1
    INCREMENT BY 1;

CREATE SEQUENCE stock_reservations_seq
    START WITH 1
    INCREMENT BY 1;


CREATE TABLE items (
       id BIGINT PRIMARY KEY,

       name VARCHAR(255) NOT NULL,

       price NUMERIC(19, 2) NOT NULL,
       available_quantity INTEGER NOT NULL,
       created_at TIMESTAMP WITH TIME ZONE NOT NULL,
       updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
       version BIGINT NOT NULL DEFAULT 0,
       CONSTRAINT chk_items_price_non_negative
           CHECK (price > 0),
       CONSTRAINT chk_items_available_quantity_non_negative
           CHECK (available_quantity >= 0)
);


CREATE TABLE stock_reservations (
        reservation_id BIGINT PRIMARY KEY,
        checkout_id UUID NOT NULL,
        item_id BIGINT NOT NULL,
        quantity INTEGER NOT NULL,
        created_at TIMESTAMP WITH TIME ZONE NOT NULL,
        CONSTRAINT uk_stock_reservations_checkout_id
            UNIQUE (checkout_id),
        CONSTRAINT fk_stock_reservations_item
            FOREIGN KEY (item_id)
                REFERENCES items (id),
        CONSTRAINT chk_stock_reservations_quantity_positive
            CHECK (quantity > 0)
);

CREATE INDEX idx_stock_reservations_item_id
    ON stock_reservations (item_id);