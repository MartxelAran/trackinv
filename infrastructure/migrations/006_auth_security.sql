-- Additive: persistent login/signup throttling. Does not change users, passwords or investment data.
CREATE TABLE IF NOT EXISTS auth_throttles (
    id VARCHAR(64) PRIMARY KEY,
    window_started_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    attempts INTEGER NOT NULL,
    blocked_until TIMESTAMP(6) WITH TIME ZONE
);
CREATE INDEX IF NOT EXISTS idx_auth_throttle_window ON auth_throttles(window_started_at);
