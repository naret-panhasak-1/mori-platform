-- V1.1 features: Favorites, Saved Drinks, Coupons, Membership Tiers, Customer Support,
-- Customer Segmentation. (Advanced Reports reads existing tables and needs no schema.)

-- ---------------------------------------------------------------- favorites
CREATE TABLE favorites (
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    product_id  UUID        NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, product_id)
);
CREATE INDEX idx_favorites_user ON favorites (user_id, created_at DESC);

-- ------------------------------------------------------------- saved drinks
-- A customised drink (product + chosen options) the customer wants to order again with one tap.
-- Prices are never stored: they are recalculated by the server whenever the drink is used.
CREATE TABLE saved_drinks (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    product_id  UUID         NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    name        VARCHAR(100) NOT NULL,
    option_ids  JSONB        NOT NULL DEFAULT '[]'::jsonb,
    quantity    INTEGER      NOT NULL DEFAULT 1 CHECK (quantity BETWEEN 1 AND 50),
    note        VARCHAR(255),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_saved_drinks_user ON saved_drinks (user_id, created_at DESC);

-- ------------------------------------------------------------------ coupons
-- Coupon -> claim -> wallet -> apply to order -> redeemed.
-- usage_limit caps the total number of claims, per_user_limit caps the claims of one customer.
CREATE TABLE coupons (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(40)    NOT NULL,
    title           VARCHAR(150)   NOT NULL,
    description     VARCHAR(1000),
    type            VARCHAR(20)    NOT NULL,
    value           NUMERIC(12, 2) NOT NULL CHECK (value > 0),
    min_order       NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (min_order >= 0),
    starts_at       TIMESTAMPTZ    NOT NULL,
    ends_at         TIMESTAMPTZ    NOT NULL,
    usage_limit     INTEGER CHECK (usage_limit IS NULL OR usage_limit > 0),
    per_user_limit  INTEGER        NOT NULL DEFAULT 1 CHECK (per_user_limit > 0),
    member_only     BOOLEAN        NOT NULL DEFAULT FALSE,
    listed          BOOLEAN        NOT NULL DEFAULT FALSE,
    active          BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT chk_coupon_type CHECK (type IN ('PERCENT_DISCOUNT', 'FIXED_DISCOUNT')),
    CONSTRAINT chk_coupon_dates CHECK (ends_at > starts_at),
    CONSTRAINT chk_coupon_percent CHECK (type <> 'PERCENT_DISCOUNT' OR value <= 100)
);
CREATE UNIQUE INDEX uq_coupons_code ON coupons (upper(code));

CREATE TABLE coupon_products (
    coupon_id   UUID NOT NULL REFERENCES coupons (id) ON DELETE CASCADE,
    product_id  UUID NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    PRIMARY KEY (coupon_id, product_id)
);

CREATE TABLE coupon_outlets (
    coupon_id  UUID NOT NULL REFERENCES coupons (id) ON DELETE CASCADE,
    outlet_id  UUID NOT NULL REFERENCES outlets (id) ON DELETE CASCADE,
    PRIMARY KEY (coupon_id, outlet_id)
);

CREATE TABLE user_coupons (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id),
    coupon_id      UUID        NOT NULL REFERENCES coupons (id),
    status         VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    claimed_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    used_order_id  UUID REFERENCES orders (id),
    used_at        TIMESTAMPTZ,
    CONSTRAINT chk_user_coupon_status CHECK (status IN ('AVAILABLE', 'USED'))
);
CREATE INDEX idx_user_coupons_user ON user_coupons (user_id, claimed_at DESC);
CREATE INDEX idx_user_coupons_coupon ON user_coupons (coupon_id);
-- A coupon wallet entry can be spent on one order only, and an order uses at most one coupon.
CREATE UNIQUE INDEX uq_user_coupons_used_order ON user_coupons (used_order_id) WHERE used_order_id IS NOT NULL;

ALTER TABLE orders ADD COLUMN user_coupon_id UUID REFERENCES user_coupons (id);

-- --------------------------------------------------------- membership tiers
-- A customer's tier is the highest active tier whose min_spend they have reached. Spend is the total of
-- their paid orders that were not cancelled or refunded, so the tier is always derived, never stored.
CREATE TABLE membership_tiers (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                  VARCHAR(60)    NOT NULL,
    min_spend             NUMERIC(12, 2) NOT NULL CHECK (min_spend >= 0),
    bonus_points_percent  INTEGER        NOT NULL DEFAULT 0 CHECK (bonus_points_percent BETWEEN 0 AND 100),
    benefits              VARCHAR(500),
    active                BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_membership_tiers_name ON membership_tiers (lower(name));
CREATE UNIQUE INDEX uq_membership_tiers_min_spend ON membership_tiers (min_spend) WHERE active;

-- ---------------------------------------------------------- customer support
CREATE SEQUENCE support_ticket_seq START WITH 1001 INCREMENT BY 1;

CREATE TABLE support_tickets (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_number  VARCHAR(20)  NOT NULL UNIQUE,
    user_id        UUID         NOT NULL REFERENCES users (id),
    order_id       UUID REFERENCES orders (id),
    category       VARCHAR(20)  NOT NULL,
    subject        VARCHAR(150) NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_ticket_category CHECK (category IN
        ('ORDER', 'PAYMENT', 'MEMBERSHIP', 'MISSING_POINTS', 'LOST_CARD', 'FEEDBACK', 'OTHER')),
    CONSTRAINT chk_ticket_status CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'))
);
CREATE INDEX idx_support_tickets_user ON support_tickets (user_id, updated_at DESC);
CREATE INDEX idx_support_tickets_status ON support_tickets (status, updated_at DESC);

CREATE TABLE support_messages (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id    UUID          NOT NULL REFERENCES support_tickets (id) ON DELETE CASCADE,
    author_id    UUID          NOT NULL REFERENCES users (id),
    author_type  VARCHAR(10)   NOT NULL,
    body         VARCHAR(2000) NOT NULL,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_support_author_type CHECK (author_type IN ('CUSTOMER', 'STAFF'))
);
CREATE INDEX idx_support_messages_ticket ON support_messages (ticket_id, created_at);

CREATE TABLE faq_items (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    question    VARCHAR(300)  NOT NULL,
    answer      VARCHAR(3000) NOT NULL,
    sort_order  INTEGER       NOT NULL DEFAULT 0,
    active      BOOLEAN       NOT NULL DEFAULT TRUE
);

-- Contact details shown on the Help screen (edited in the admin app).
INSERT INTO app_config (key, value)
VALUES ('support.contact', '{"phone":"","email":"","hours":""}'::jsonb);

-- ------------------------------------------------------ customer segmentation
-- A segment is a saved set of rules evaluated live against customers. Segments are switched off, never deleted,
-- because campaigns refer to them.
CREATE TABLE customer_segments (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name         VARCHAR(100) NOT NULL,
    description  VARCHAR(500),
    rules        JSONB        NOT NULL DEFAULT '{}'::jsonb,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_customer_segments_name ON customer_segments (lower(name));

-- Campaigns can now target a segment.
ALTER TABLE notification_campaigns ADD COLUMN segment_id UUID REFERENCES customer_segments (id);
ALTER TABLE notification_campaigns DROP CONSTRAINT chk_campaign_audience;
ALTER TABLE notification_campaigns ADD CONSTRAINT chk_campaign_audience CHECK (audience IN ('ALL', 'MEMBERS', 'SEGMENT'));
ALTER TABLE notification_campaigns ADD CONSTRAINT chk_campaign_segment CHECK ((audience = 'SEGMENT') = (segment_id IS NOT NULL));

-- Helps the per-customer order aggregates used by tiers, segments and reports.
CREATE INDEX idx_orders_user_paid ON orders (user_id, paid_at) WHERE paid_at IS NOT NULL;
CREATE INDEX idx_orders_outlet_paid ON orders (outlet_id, paid_at) WHERE paid_at IS NOT NULL;
