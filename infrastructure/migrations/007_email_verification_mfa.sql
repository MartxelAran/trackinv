-- Existing accounts retain access. Only new public registrations require email verification.
BEGIN;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS verification_token_hash VARCHAR(64);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS verification_expires_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS verification_sent_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS mfa_secret VARCHAR(255);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS pending_mfa_secret VARCHAR(255);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS pending_mfa_expires_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS last_totp_step BIGINT;
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS recovery_code_hashes VARCHAR(700);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS security_version BIGINT NOT NULL DEFAULT 0;
COMMIT;
