ALTER TABLE transactions
    ADD COLUMN receiver_id INTEGER,
    ADD COLUMN note        VARCHAR(100);

ALTER TABLE transactions
    ADD CONSTRAINT fk_transactions_receiver FOREIGN KEY (receiver_id) REFERENCES users (id),

    ADD CONSTRAINT ck_transactions_receiver CHECK ((type = 'TRANSFER') = (receiver_id IS NOT NULL)),

    ADD CONSTRAINT ck_transactions_no_self  CHECK (receiver_id IS NULL OR receiver_id <> created_by);

CREATE INDEX idx_transactions_receiver ON transactions (receiver_id, id DESC);