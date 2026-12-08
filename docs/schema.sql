-- Locksyra — Production MySQL 8/9 Schema Reference
-- Your Documents. Your Control. Your Security.
-- Matches JPA entities in src/main/java/secure_vault/entity/

CREATE DATABASE IF NOT EXISTS secure_vault
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE secure_vault;

CREATE TABLE IF NOT EXISTS users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  email VARCHAR(190) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NULL,
  full_name VARCHAR(120) NOT NULL,
  avatar_url VARCHAR(500) NULL,
  role VARCHAR(20) NOT NULL DEFAULT 'USER',
  email_verified BOOLEAN NOT NULL DEFAULT FALSE,
  two_factor_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  two_factor_secret VARCHAR(128) NULL,
  oauth_provider VARCHAR(40) NULL,
  oauth_provider_id VARCHAR(190) NULL,
  storage_quota_bytes BIGINT NOT NULL DEFAULT 1073741824,
  storage_used_bytes BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMP(6) NOT NULL,
  updated_at TIMESTAMP(6) NOT NULL,
  INDEX idx_users_oauth (oauth_provider, oauth_provider_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS folders (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(120) NOT NULL,
  owner_id BIGINT NOT NULL,
  parent_id BIGINT NULL,
  color VARCHAR(24) NULL,
  created_at TIMESTAMP(6) NOT NULL,
  updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_folders_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT fk_folders_parent FOREIGN KEY (parent_id) REFERENCES folders(id) ON DELETE CASCADE,
  INDEX idx_folders_owner (owner_id),
  INDEX idx_folders_owner_parent (owner_id, parent_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS documents (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_id BIGINT NOT NULL,
  folder_id BIGINT NULL,
  original_filename VARCHAR(255) NOT NULL,
  display_name VARCHAR(255) NOT NULL,
  storage_key VARCHAR(255) NOT NULL UNIQUE,
  storage_provider VARCHAR(20) NOT NULL,
  mime_type VARCHAR(150) NOT NULL,
  extension VARCHAR(20) NOT NULL,
  size_bytes BIGINT NOT NULL,
  sha256_checksum CHAR(64) NOT NULL,
  description VARCHAR(500) NULL,
  starred BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP(6) NOT NULL,
  updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_documents_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT fk_documents_folder FOREIGN KEY (folder_id) REFERENCES folders(id) ON DELETE SET NULL,
  INDEX idx_documents_owner (owner_id),
  INDEX idx_documents_owner_folder (owner_id, folder_id),
  INDEX idx_documents_owner_created (owner_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS document_shares (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  document_id BIGINT NOT NULL,
  shared_by_user_id BIGINT NOT NULL,
  shared_with_user_id BIGINT NULL,
  share_token VARCHAR(128) NULL UNIQUE,
  share_type VARCHAR(16) NOT NULL,
  permission VARCHAR(16) NOT NULL,
  expires_at TIMESTAMP(6) NULL,
  revoked BOOLEAN NOT NULL DEFAULT FALSE,
  access_count BIGINT NOT NULL DEFAULT 0,
  last_accessed_at TIMESTAMP(6) NULL,
  created_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_shares_document FOREIGN KEY (document_id) REFERENCES documents(id) ON DELETE CASCADE,
  CONSTRAINT fk_shares_by FOREIGN KEY (shared_by_user_id) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT fk_shares_with FOREIGN KEY (shared_with_user_id) REFERENCES users(id) ON DELETE CASCADE,
  INDEX idx_shares_document (document_id),
  INDEX idx_shares_shared_with (shared_with_user_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS refresh_tokens (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  expires_at TIMESTAMP(6) NOT NULL,
  revoked BOOLEAN NOT NULL DEFAULT FALSE,
  user_agent VARCHAR(255) NULL,
  ip_address VARCHAR(64) NULL,
  created_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  INDEX idx_refresh_user (user_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS email_verifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  expires_at TIMESTAMP(6) NOT NULL,
  used BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_email_verify_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  INDEX idx_email_verify_user (user_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS password_reset_tokens (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL UNIQUE,
  expires_at TIMESTAMP(6) NOT NULL,
  used BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_pwd_reset_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  INDEX idx_pwd_reset_user (user_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS activity_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  document_id BIGINT NULL,
  document_name VARCHAR(255) NULL,
  folder_id BIGINT NULL,
  action VARCHAR(40) NOT NULL,
  details VARCHAR(500) NULL,
  ip_address VARCHAR(64) NULL,
  user_agent VARCHAR(255) NULL,
  created_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_activity_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  INDEX idx_activity_user_created (user_id, created_at),
  INDEX idx_activity_document (document_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS webauthn_credentials (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  credential_id VARCHAR(512) NOT NULL UNIQUE,
  public_key_cose TEXT NOT NULL,
  algorithm INT NOT NULL,
  signature_count BIGINT NOT NULL DEFAULT 0,
  label VARCHAR(100) NOT NULL,
  transports VARCHAR(255) NULL,
  created_at TIMESTAMP(6) NOT NULL,
  last_used_at TIMESTAMP(6) NULL,
  CONSTRAINT fk_webauthn_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  INDEX idx_webauthn_user (user_id)
) ENGINE=InnoDB;
