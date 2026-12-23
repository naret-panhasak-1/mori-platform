-- MORI platform: initial schema (MVP scope). PostgreSQL 16.

CREATE TABLE markets (
    code              VARCHAR(2)  PRIMARY KEY,
    name              VARCHAR(100) NOT NULL,
    currency          VARCHAR(3)  NOT NULL,
    timezone          VARCHAR(50) NOT NULL,
    default_language  VARCHAR(5)  NOT NULL,
    features          JSONB       NOT NULL DEFAULT '{}'::jsonb,
    active            BOOLEAN     NOT NULL DEFAULT TRUE
);

INSERT INTO markets (code, name, currency, timezone, default_language, features)
VALUES ('KH', 'Cambodia', 'USD', 'Asia/Phnom_Penh', 'km',
        '{"loyalty":true,"membership":true,"promotions":true,"outlets":true,"pickup":true,"selfOrder":true,"qrPayment":true,"points":true}'::jsonb);

CREATE TABLE users (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone              VARCHAR(32) UNIQUE,
    email              VARCHAR(255) UNIQUE,
    password_hash      VARCHAR(100),
    full_name          VARCHAR(100),
    date_of_birth      DATE,
    gender             VARCHAR(10),
    preferred_language VARCHAR(5)  NOT NULL DEFAULT 'en',
    profile_image_url  VARCHAR(500),
    market_code        VARCHAR(2)  NOT NULL DEFAULT 'KH' REFERENCES markets (code),
    role               VARCHAR(30) NOT NULL DEFAULT 'CUSTOMER',
    status             VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    terms_accepted_at  TIMESTAMPTZ,
    last_login_at      TIMESTAMPTZ,
    deleted_at         TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_users_identity CHECK (phone IS NOT NULL OR email IS NOT NULL),
    CONSTRAINT chk_users_role CHECK (role IN ('CUSTOMER', 'SUPER_ADMIN', 'ADMIN', 'OUTLET_MANAGER', 'OUTLET_STAFF')),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'LOCKED', 'DELETED')),
    CONSTRAINT chk_users_gender CHECK (gender IS NULL OR gender IN ('MALE', 'FEMALE', 'OTHER'))
);
CREATE INDEX idx_users_role ON users (role);

CREATE TABLE refresh_tokens (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash   VARCHAR(64) NOT NULL UNIQUE,
    device_id    VARCHAR(100),
    device_name  VARCHAR(150),
    expires_at   TIMESTAMPTZ NOT NULL,
    revoked_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);

CREATE TABLE device_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    device_id   VARCHAR(100) NOT NULL,
    fcm_token   VARCHAR(500) NOT NULL,
    platform    VARCHAR(10) NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_device_tokens UNIQUE (user_id, device_id),
    CONSTRAINT chk_device_platform CHECK (platform IN ('ANDROID', 'IOS', 'WEB'))
);

CREATE TABLE outlets (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    market_code        VARCHAR(2)   NOT NULL DEFAULT 'KH' REFERENCES markets (code),
    name               VARCHAR(150) NOT NULL,
    address            VARCHAR(500) NOT NULL,
    city               VARCHAR(100),
    district           VARCHAR(100),
    latitude           NUMERIC(9, 6) NOT NULL,
    longitude          NUMERIC(9, 6) NOT NULL,
    phone              VARCHAR(32),
    opening_hours      JSONB        NOT NULL DEFAULT '{}'::jsonb,
    status             VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    pickup_enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    self_order_enabled BOOLEAN      NOT NULL DEFAULT TRUE,
    prep_minutes       INTEGER      NOT NULL DEFAULT 10,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_outlet_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'CLOSED_TEMPORARILY'))
);
CREATE INDEX idx_outlets_market_status ON outlets (market_code, status);

CREATE TABLE outlet_tables (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    outlet_id  UUID        NOT NULL REFERENCES outlets (id) ON DELETE CASCADE,
    label      VARCHAR(50) NOT NULL,
    qr_token   VARCHAR(64) NOT NULL UNIQUE,
    active     BOOLEAN     NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_outlet_table_label UNIQUE (outlet_id, label)
);

CREATE TABLE staff_outlets (
    user_id    UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    outlet_id  UUID NOT NULL REFERENCES outlets (id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, outlet_id)
);

CREATE TABLE categories (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(100) NOT NULL UNIQUE,
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    active      BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE products (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    category_id  UUID          NOT NULL REFERENCES categories (id),
    name         VARCHAR(150)  NOT NULL,
    description  VARCHAR(2000),
    image_url    VARCHAR(500),
    base_price   NUMERIC(12, 2) NOT NULL CHECK (base_price >= 0),
    active       BOOLEAN       NOT NULL DEFAULT TRUE,
    featured     BOOLEAN       NOT NULL DEFAULT FALSE,
    sort_order   INTEGER       NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_products_category ON products (category_id);

CREATE TABLE option_groups (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(100) NOT NULL,
    type        VARCHAR(20)  NOT NULL,
    min_select  INTEGER      NOT NULL DEFAULT 0,
    max_select  INTEGER      NOT NULL DEFAULT 1,
    CONSTRAINT chk_option_group_type CHECK (type IN ('SIZE', 'SUGAR', 'ICE', 'TOPPING')),
    CONSTRAINT chk_option_group_select CHECK (min_select >= 0 AND max_select >= min_select)
);

CREATE TABLE options (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id     UUID           NOT NULL REFERENCES option_groups (id) ON DELETE CASCADE,
    name         VARCHAR(100)   NOT NULL,
    price_delta  NUMERIC(12, 2) NOT NULL DEFAULT 0,
    sort_order   INTEGER        NOT NULL DEFAULT 0,
    active       BOOLEAN        NOT NULL DEFAULT TRUE
);
CREATE INDEX idx_options_group ON options (group_id);

CREATE TABLE product_option_groups (
    product_id  UUID NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    group_id    UUID NOT NULL REFERENCES option_groups (id) ON DELETE CASCADE,
    PRIMARY KEY (product_id, group_id)
);

CREATE TABLE outlet_product_availability (
    outlet_id   UUID    NOT NULL REFERENCES outlets (id) ON DELETE CASCADE,
    product_id  UUID    NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    available   BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (outlet_id, product_id)
);

CREATE TABLE promotions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title         VARCHAR(150)  NOT NULL,
    description   VARCHAR(2000),
    banner_url    VARCHAR(500),
    type          VARCHAR(30)   NOT NULL,
    value         NUMERIC(12, 2) NOT NULL DEFAULT 0,
    min_order     NUMERIC(12, 2) NOT NULL DEFAULT 0,
    member_only   BOOLEAN       NOT NULL DEFAULT FALSE,
    usage_limit   INTEGER,
    starts_at     TIMESTAMPTZ   NOT NULL,
    ends_at       TIMESTAMPTZ   NOT NULL,
    active        BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT chk_promotion_type CHECK (type IN ('PERCENT_DISCOUNT', 'FIXED_DISCOUNT', 'FREE_TOPPING', 'BONUS_POINTS')),
    CONSTRAINT chk_promotion_dates CHECK (ends_at > starts_at)
);

CREATE TABLE promotion_products (
    promotion_id UUID NOT NULL REFERENCES promotions (id) ON DELETE CASCADE,
    product_id   UUID NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    PRIMARY KEY (promotion_id, product_id)
);

CREATE TABLE promotion_outlets (
    promotion_id UUID NOT NULL REFERENCES promotions (id) ON DELETE CASCADE,
    outlet_id    UUID NOT NULL REFERENCES outlets (id) ON DELETE CASCADE,
    PRIMARY KEY (promotion_id, outlet_id)
);

CREATE TABLE promotion_usages (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    promotion_id  UUID        NOT NULL REFERENCES promotions (id),
    user_id       UUID        NOT NULL REFERENCES users (id),
    order_id      UUID,
    used_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_promotion_usages_promo_user ON promotion_usages (promotion_id, user_id);

CREATE SEQUENCE order_number_seq START WITH 1001 INCREMENT BY 1;

CREATE TABLE orders (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number     VARCHAR(20)    NOT NULL UNIQUE,
    user_id          UUID           NOT NULL REFERENCES users (id),
    outlet_id        UUID           NOT NULL REFERENCES outlets (id),
    type             VARCHAR(20)    NOT NULL,
    table_id         UUID REFERENCES outlet_tables (id),
    status           VARCHAR(30)    NOT NULL DEFAULT 'PENDING_PAYMENT',
    pickup_time      TIMESTAMPTZ,
    subtotal         NUMERIC(12, 2) NOT NULL,
    discount_total   NUMERIC(12, 2) NOT NULL DEFAULT 0,
    points_discount  NUMERIC(12, 2) NOT NULL DEFAULT 0,
    total            NUMERIC(12, 2) NOT NULL,
    currency         VARCHAR(3)     NOT NULL DEFAULT 'USD',
    promotion_id     UUID REFERENCES promotions (id),
    note             VARCHAR(500),
    idempotency_key  VARCHAR(100)   NOT NULL,
    paid_at          TIMESTAMPTZ,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_orders_idempotency UNIQUE (user_id, idempotency_key),
    CONSTRAINT chk_order_type CHECK (type IN ('PICKUP', 'SELF_ORDER')),
    CONSTRAINT chk_order_status CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'ACCEPTED', 'PREPARING', 'READY', 'COMPLETED', 'CANCELLED', 'REFUNDED'))
);
CREATE INDEX idx_orders_user_created ON orders (user_id, created_at DESC);
CREATE INDEX idx_orders_outlet_status ON orders (outlet_id, status);

ALTER TABLE promotion_usages
    ADD CONSTRAINT fk_promotion_usages_order FOREIGN KEY (order_id) REFERENCES orders (id);

CREATE TABLE order_items (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id      UUID           NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id    UUID           NOT NULL REFERENCES products (id),
    product_name  VARCHAR(150)   NOT NULL,
    quantity      INTEGER        NOT NULL CHECK (quantity > 0),
    unit_price    NUMERIC(12, 2) NOT NULL,
    options       JSONB          NOT NULL DEFAULT '[]'::jsonb,
    line_total    NUMERIC(12, 2) NOT NULL,
    note          VARCHAR(255)
);
CREATE INDEX idx_order_items_order ON order_items (order_id);

CREATE TABLE order_status_history (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id       UUID        NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    status         VARCHAR(30) NOT NULL,
    actor_user_id  UUID REFERENCES users (id),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_order_status_history_order ON order_status_history (order_id, created_at);

CREATE TABLE payments (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id         UUID           NOT NULL REFERENCES orders (id),
    provider         VARCHAR(50)    NOT NULL,
    method           VARCHAR(20)    NOT NULL,
    provider_ref     VARCHAR(150),
    status           VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    amount           NUMERIC(12, 2) NOT NULL,
    currency         VARCHAR(3)     NOT NULL DEFAULT 'USD',
    qr_payload       VARCHAR(2000),
    failure_reason   VARCHAR(500),
    idempotency_key  VARCHAR(100)   NOT NULL UNIQUE,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT chk_payment_method CHECK (method IN ('MEMBERSHIP_CARD', 'QR', 'CARD', 'MOBILE')),
    CONSTRAINT chk_payment_status CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'CANCELLED', 'REFUNDED'))
);
CREATE INDEX idx_payments_order ON payments (order_id);
CREATE UNIQUE INDEX uq_payments_provider_ref ON payments (provider, provider_ref) WHERE provider_ref IS NOT NULL;

CREATE TABLE payment_webhook_events (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider    VARCHAR(50)  NOT NULL,
    event_id    VARCHAR(150) NOT NULL,
    payload     JSONB        NOT NULL,
    processed   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_webhook_event UNIQUE (provider, event_id)
);

CREATE TABLE membership_cards (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID           NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    card_hash     VARCHAR(64)    NOT NULL UNIQUE,
    last4         VARCHAR(4)     NOT NULL,
    status        VARCHAR(20)    NOT NULL DEFAULT 'ACTIVE',
    balance       NUMERIC(12, 2) NOT NULL DEFAULT 0,
    is_default    BOOLEAN        NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT chk_card_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'BLOCKED'))
);
CREATE INDEX idx_membership_cards_user ON membership_cards (user_id);
CREATE UNIQUE INDEX uq_membership_cards_default ON membership_cards (user_id) WHERE is_default;

CREATE TABLE loyalty_ledger (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id),
    balance_type   VARCHAR(10) NOT NULL,
    type           VARCHAR(30) NOT NULL,
    amount         INTEGER     NOT NULL,
    balance_after  INTEGER     NOT NULL CHECK (balance_after >= 0),
    ref_type       VARCHAR(30),
    ref_id         UUID,
    note           VARCHAR(255),
    expires_at     TIMESTAMPTZ,
    created_by     UUID REFERENCES users (id),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_ledger_balance_type CHECK (balance_type IN ('POINTS', 'BUBBLES')),
    CONSTRAINT chk_ledger_type CHECK (type IN ('PURCHASE', 'BONUS', 'PROMOTION', 'REDEMPTION', 'REVERSAL', 'EXPIRATION', 'MANUAL_ADJUSTMENT'))
);
CREATE INDEX idx_loyalty_ledger_user ON loyalty_ledger (user_id, balance_type, created_at DESC);

CREATE TABLE loyalty_rules (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    points_per_unit   INTEGER NOT NULL DEFAULT 10,
    bubbles_per_unit  INTEGER NOT NULL DEFAULT 1,
    points_expiry_days INTEGER,
    active            BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO loyalty_rules (points_per_unit, bubbles_per_unit) VALUES (10, 1);

CREATE TABLE rewards (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          VARCHAR(150) NOT NULL,
    description   VARCHAR(500),
    cost_bubbles  INTEGER      NOT NULL CHECK (cost_bubbles > 0),
    active        BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category    VARCHAR(20) NOT NULL,
    title       VARCHAR(150) NOT NULL,
    body        VARCHAR(1000) NOT NULL,
    deep_link   VARCHAR(255),
    read_at     TIMESTAMPTZ,
    scheduled_at TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_notification_category CHECK (category IN ('ORDER', 'PAYMENT', 'LOYALTY', 'PROMOTION', 'MEMBERSHIP', 'SYSTEM'))
);
CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC);

CREATE TABLE banners (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title        VARCHAR(150) NOT NULL,
    text         VARCHAR(500),
    image_url    VARCHAR(500) NOT NULL,
    destination  VARCHAR(255),
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    starts_at    TIMESTAMPTZ,
    ends_at      TIMESTAMPTZ
);

CREATE TABLE app_config (
    key         VARCHAR(100) PRIMARY KEY,
    value       JSONB        NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
INSERT INTO app_config (key, value) VALUES
    ('app.version', '{"minimum":"1.0.0","latest":"1.0.0","maintenance":false}'::jsonb);

CREATE TABLE audit_logs (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id     UUID REFERENCES users (id),
    action       VARCHAR(100) NOT NULL,
    entity_type  VARCHAR(50)  NOT NULL,
    entity_id    VARCHAR(64),
    before_state JSONB,
    after_state  JSONB,
    ip_address   VARCHAR(64),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_id, created_at DESC);

-- Ledger and audit log are append-only.
CREATE FUNCTION forbid_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_loyalty_ledger_immutable
    BEFORE UPDATE OR DELETE ON loyalty_ledger
    FOR EACH ROW EXECUTE FUNCTION forbid_mutation();

CREATE TRIGGER trg_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION forbid_mutation();
