-- Store pending TOTP secret and expiry separately until verified so active 2FA cannot be overwritten unauthenticated
ALTER TABLE users
  ADD COLUMN two_factor_pending_secret VARCHAR(128) DEFAULT NULL,
  ADD COLUMN two_factor_pending_expires_at DATETIME(6) DEFAULT NULL;
