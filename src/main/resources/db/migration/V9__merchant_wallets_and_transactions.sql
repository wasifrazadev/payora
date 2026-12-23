-- 1) wallets: new type MERCHANT
ALTER TABLE wallets ADD COLUMN merchant_id BIGINT;

ALTER TABLE wallets DROP CONSTRAINT ck_wallets_type;
ALTER TABLE wallets DROP CONSTRAINT ck_wallets_owner;

ALTER TABLE wallets
    ADD CONSTRAINT fk_wallets_merchant FOREIGN KEY (merchant_id) REFERENCES merchants (id),
    ADD CONSTRAINT uq_wallets_merchant UNIQUE (merchant_id),
    ADD CONSTRAINT ck_wallets_type CHECK (type IN ('USER', 'SYSTEM', 'MERCHANT')),
    -- every wallet has one owner only: user, system, merchant
    ADD CONSTRAINT ck_wallets_owner CHECK (
        (type = 'USER'     AND user_id IS NOT NULL AND system_code IS NULL     AND merchant_id IS NULL) OR
        (type = 'SYSTEM'   AND user_id IS NULL     AND system_code IS NOT NULL AND merchant_id IS NULL) OR
        (type = 'MERCHANT' AND user_id IS NULL     AND system_code IS NULL     AND merchant_id IS NOT NULL)
    );

-- 2) transactions: new types and merchant_id
ALTER TABLE transactions ADD COLUMN merchant_id BIGINT;

ALTER TABLE transactions DROP CONSTRAINT ck_transactions_type;

ALTER TABLE transactions
    ADD CONSTRAINT fk_transactions_merchant FOREIGN KEY (merchant_id) REFERENCES merchants (id),
    ADD CONSTRAINT ck_transactions_type CHECK (type IN
        ('TOPUP', 'TRANSFER', 'WITHDRAWAL', 'REVERSAL', 'MERCHANT_DEPOSIT', 'MERCHANT_WITHDRAWAL')),
    ADD CONSTRAINT ck_transactions_merchant CHECK
        (type NOT IN ('MERCHANT_DEPOSIT', 'MERCHANT_WITHDRAWAL') OR merchant_id IS NOT NULL);

CREATE INDEX idx_transactions_merchant ON transactions (merchant_id, id DESC);