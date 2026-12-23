-- Membership cards are issued (pre-registered) by the business and linked to a customer with number + PIN.
ALTER TABLE membership_cards ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE membership_cards ADD COLUMN pin_hash VARCHAR(100);
ALTER TABLE membership_cards ADD COLUMN linked_at TIMESTAMPTZ;

CREATE TABLE card_transactions (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    card_id        UUID           NOT NULL REFERENCES membership_cards (id),
    type           VARCHAR(20)    NOT NULL,
    amount         NUMERIC(12, 2) NOT NULL,
    balance_after  NUMERIC(12, 2) NOT NULL CHECK (balance_after >= 0),
    order_id       UUID REFERENCES orders (id),
    note           VARCHAR(255),
    created_by     UUID REFERENCES users (id),
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT chk_card_tx_type CHECK (type IN ('TOPUP', 'PAYMENT', 'REFUND', 'ADJUSTMENT'))
);
CREATE INDEX idx_card_tx_card ON card_transactions (card_id, created_at DESC);
CREATE UNIQUE INDEX uq_card_tx_payment_order ON card_transactions (order_id) WHERE type = 'PAYMENT';
CREATE UNIQUE INDEX uq_card_tx_refund_order ON card_transactions (order_id) WHERE type = 'REFUND';

CREATE TRIGGER trg_card_transactions_immutable
    BEFORE UPDATE OR DELETE ON card_transactions
    FOR EACH ROW EXECUTE FUNCTION forbid_mutation();

-- Rewards: what each reward does, and the vouchers customers own after redeeming Reward Bubbles.
ALTER TABLE rewards ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'FIXED_DISCOUNT';
ALTER TABLE rewards ADD COLUMN value NUMERIC(12, 2) NOT NULL DEFAULT 0;
ALTER TABLE rewards ADD COLUMN validity_days INTEGER NOT NULL DEFAULT 30;
ALTER TABLE rewards ADD CONSTRAINT chk_reward_type CHECK (type IN ('FREE_DRINK', 'FREE_TOPPING', 'FIXED_DISCOUNT'));

CREATE TABLE user_rewards (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID        NOT NULL REFERENCES users (id),
    reward_id     UUID        NOT NULL REFERENCES rewards (id),
    status        VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    expires_at    TIMESTAMPTZ NOT NULL,
    used_order_id UUID REFERENCES orders (id),
    redeemed_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    used_at       TIMESTAMPTZ,
    CONSTRAINT chk_user_reward_status CHECK (status IN ('AVAILABLE', 'USED', 'EXPIRED'))
);
CREATE INDEX idx_user_rewards_user ON user_rewards (user_id, redeemed_at DESC);
CREATE UNIQUE INDEX uq_user_rewards_used_order ON user_rewards (used_order_id) WHERE used_order_id IS NOT NULL;

-- Orders remember which reward and how many points were spent.
ALTER TABLE orders ADD COLUMN user_reward_id UUID REFERENCES user_rewards (id);
ALTER TABLE orders ADD COLUMN points_redeemed INTEGER NOT NULL DEFAULT 0 CHECK (points_redeemed >= 0);

-- Points are worth money at redemption time: this many points = 1 currency unit.
ALTER TABLE loyalty_rules ADD COLUMN redeem_points_per_unit INTEGER NOT NULL DEFAULT 100 CHECK (redeem_points_per_unit > 0);

-- Redeeming points on an order (and returning them) happens at most once per order.
CREATE UNIQUE INDEX uq_ledger_order_redemption ON loyalty_ledger (ref_id, balance_type)
    WHERE type = 'REDEMPTION' AND ref_type = 'ORDER_REDEMPTION';
CREATE UNIQUE INDEX uq_ledger_order_redemption_return ON loyalty_ledger (ref_id, balance_type)
    WHERE type = 'REVERSAL' AND ref_type = 'ORDER_REDEMPTION';
