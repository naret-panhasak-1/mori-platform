-- Deterministic ordering for ledger reads.
ALTER TABLE loyalty_ledger ADD COLUMN seq BIGINT GENERATED ALWAYS AS IDENTITY;
CREATE INDEX idx_loyalty_ledger_user_seq ON loyalty_ledger (user_id, balance_type, seq DESC);

-- Idempotency: an order can earn / be reversed at most once per balance type.
CREATE UNIQUE INDEX uq_ledger_purchase_ref ON loyalty_ledger (ref_id, balance_type)
    WHERE type = 'PURCHASE' AND ref_type = 'ORDER';
CREATE UNIQUE INDEX uq_ledger_promotion_ref ON loyalty_ledger (ref_id, balance_type)
    WHERE type = 'PROMOTION' AND ref_type = 'ORDER';
CREATE UNIQUE INDEX uq_ledger_reversal_ref ON loyalty_ledger (ref_id, balance_type)
    WHERE type = 'REVERSAL' AND ref_type = 'ORDER';

-- A promotion is used at most once per order.
CREATE UNIQUE INDEX uq_promotion_usage_order ON promotion_usages (order_id) WHERE order_id IS NOT NULL;

-- A payment that arrives after its order was cancelled or already paid needs a manual refund.
ALTER TABLE payments DROP CONSTRAINT chk_payment_status;
ALTER TABLE payments ADD CONSTRAINT chk_payment_status
    CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'CANCELLED', 'REFUNDED', 'REFUND_REQUIRED'));

-- Exactly one successful payment per order.
CREATE UNIQUE INDEX uq_payments_one_success_per_order ON payments (order_id) WHERE status = 'SUCCESS';
