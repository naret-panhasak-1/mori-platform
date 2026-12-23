-- Admin-created broadcast messages (immediate or scheduled).
CREATE TABLE notification_campaigns (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title            VARCHAR(150)  NOT NULL,
    body             VARCHAR(1000) NOT NULL,
    category         VARCHAR(20)   NOT NULL DEFAULT 'PROMOTION',
    deep_link        VARCHAR(255),
    audience         VARCHAR(20)   NOT NULL DEFAULT 'ALL',
    scheduled_at     TIMESTAMPTZ   NOT NULL,
    status           VARCHAR(20)   NOT NULL DEFAULT 'SCHEDULED',
    sent_at          TIMESTAMPTZ,
    recipient_count  INTEGER,
    created_by       UUID REFERENCES users (id),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_campaign_category CHECK (category IN ('ORDER', 'PAYMENT', 'LOYALTY', 'PROMOTION', 'MEMBERSHIP', 'SYSTEM')),
    CONSTRAINT chk_campaign_audience CHECK (audience IN ('ALL', 'MEMBERS')),
    CONSTRAINT chk_campaign_status CHECK (status IN ('SCHEDULED', 'SENT', 'CANCELLED'))
);
CREATE INDEX idx_campaigns_due ON notification_campaigns (status, scheduled_at);
CREATE INDEX idx_orders_paid_at ON orders (paid_at) WHERE paid_at IS NOT NULL;
CREATE INDEX idx_users_created ON users (role, created_at DESC);
