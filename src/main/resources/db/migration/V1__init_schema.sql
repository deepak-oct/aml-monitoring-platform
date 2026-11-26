-- Synthetic data only. Never load real customer data into this project.

CREATE TABLE customers (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(200) NOT NULL,
    country     CHAR(2)      NOT NULL,
    risk_score  INT          NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE accounts (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    customer_id UUID         NOT NULL REFERENCES customers(id),
    iban        VARCHAR(34)  NOT NULL UNIQUE,
    currency    CHAR(3)      NOT NULL,
    opened_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_accounts_customer ON accounts(customer_id);

CREATE TABLE transactions (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id           UUID           NOT NULL REFERENCES accounts(id),
    counterparty_account VARCHAR(34)    NOT NULL,
    counterparty_country CHAR(2)        NOT NULL,
    amount               NUMERIC(18, 2) NOT NULL CHECK (amount > 0),
    currency             CHAR(3)        NOT NULL,
    direction            VARCHAR(3)     NOT NULL CHECK (direction IN ('IN', 'OUT')),
    booked_at            TIMESTAMPTZ    NOT NULL,
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT now()
);
CREATE INDEX idx_tx_account_booked ON transactions(account_id, booked_at DESC);

CREATE TABLE alerts (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID         NOT NULL REFERENCES transactions(id),
    rule_code      VARCHAR(50)  NOT NULL,
    severity       VARCHAR(10)  NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    status         VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    explanation    TEXT,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_alerts_status ON alerts(status, created_at DESC);

CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    event_type  VARCHAR(50)  NOT NULL,
    entity_type VARCHAR(50)  NOT NULL,
    entity_id   VARCHAR(64),
    payload     JSONB,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
