-- Ground-truth label of the synthetic generator, used to evaluate the rules later
ALTER TABLE transactions ADD COLUMN scenario VARCHAR(30);

-- Why a rule fired (counts, amounts, windows)
ALTER TABLE alerts ADD COLUMN evidence JSONB;

-- One alert per transaction and rule: makes reprocessing safe (idempotent)
ALTER TABLE alerts ADD CONSTRAINT uq_alert_tx_rule UNIQUE (transaction_id, rule_code);

CREATE INDEX idx_tx_account_dir_booked ON transactions(account_id, direction, booked_at);
