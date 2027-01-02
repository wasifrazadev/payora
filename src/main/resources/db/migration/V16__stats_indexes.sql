-- Indexes for the statistics queries
CREATE INDEX idx_payment_requests_paid ON payment_requests (merchant_id, paid_at) WHERE paid_at IS NOT NULL;
CREATE INDEX idx_refunds_merchant_created ON refunds (merchant_id, created_at);
CREATE INDEX idx_transactions_receiver_created ON transactions (receiver_id, created_at) WHERE receiver_id IS NOT NULL;