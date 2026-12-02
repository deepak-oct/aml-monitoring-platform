-- Which part of the system created the alert: the live stream rules or the nightly batch
ALTER TABLE alerts ADD COLUMN detected_by VARCHAR(10) NOT NULL DEFAULT 'STREAM'
    CHECK (detected_by IN ('STREAM', 'BATCH'));

ALTER TABLE customers ADD COLUMN risk_updated_at TIMESTAMPTZ;

-- History of batch runs: when, how long, what it changed, and whether it failed
CREATE TABLE job_runs (
    id               BIGSERIAL PRIMARY KEY,
    job_name         VARCHAR(50)  NOT NULL,
    status           VARCHAR(10)  NOT NULL CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED', 'SKIPPED')),
    started_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at      TIMESTAMPTZ,
    duration_ms      BIGINT,
    alerts_created   INT,
    customers_scored INT,
    error            TEXT
);
CREATE INDEX idx_job_runs_started ON job_runs(job_name, started_at DESC);

-- The structuring back-fill only looks at transfers inside the reporting band.
-- A partial index keeps that scan small as the transactions table grows.
CREATE INDEX idx_tx_structuring_band ON transactions(account_id, direction, booked_at)
    WHERE amount >= 9000 AND amount < 10000;

-- Alert lookups per transaction (used when summing alerts per customer)
CREATE INDEX idx_alerts_transaction ON alerts(transaction_id);
