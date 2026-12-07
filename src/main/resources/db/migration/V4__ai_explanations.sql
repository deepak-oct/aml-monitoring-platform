-- The AI only ever writes a DRAFT. A human analyst approves or rejects it.
ALTER TABLE alerts ADD COLUMN explanation_status VARCHAR(10) NOT NULL DEFAULT 'NONE'
    CHECK (explanation_status IN ('NONE', 'DRAFT', 'APPROVED', 'REJECTED'));
ALTER TABLE alerts ADD COLUMN explanation_reviewed_at TIMESTAMPTZ;

-- Every call to a language model is recorded: what was sent (already masked), what came
-- back, whether the output guard blocked it, and how long it took.
CREATE TABLE ai_call_log (
    id            BIGSERIAL PRIMARY KEY,
    alert_id      UUID         REFERENCES alerts(id),
    provider      VARCHAR(20)  NOT NULL,
    model         VARCHAR(100) NOT NULL,
    status        VARCHAR(10)  NOT NULL CHECK (status IN ('OK', 'BLOCKED', 'FAILED')),
    system_prompt TEXT         NOT NULL,
    user_prompt   TEXT         NOT NULL,
    response      TEXT,
    guard_blocks  TEXT,
    guard_warnings TEXT,
    latency_ms    BIGINT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_ai_call_log_alert ON ai_call_log(alert_id, created_at DESC);
