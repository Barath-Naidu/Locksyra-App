-- Locksyra V1 Initial Schema (MySQL 8 / MySQL 9 compatible, matches Hibernate 7 entity mappings)

CREATE TABLE IF NOT EXISTS users (
  id BIGINT NOT NULL AUTO_INCREMENT,
  avatar_url VARCHAR(500) DEFAULT NULL,
  created_at DATETIME(6) NOT NULL,
  email VARCHAR(190) NOT NULL,
  email_verified BIT(1) NOT NULL DEFAULT b'0',
  full_name VARCHAR(120) NOT NULL,
  oauth_provider VARCHAR(40) DEFAULT NULL,
  oauth_provider_id VARCHAR(190) DEFAULT NULL,
  password_hash VARCHAR(255) DEFAULT NULL,
  role ENUM('ADMIN', 'USER') NOT NULL DEFAULT 'USER',
  storage_quota_bytes BIGINT NOT NULL DEFAULT 1073741824,
  storage_used_bytes BIGINT NOT NULL DEFAULT 0,
  two_factor_enabled BIT(1) NOT NULL DEFAULT b'0',
  two_factor_secret VARCHAR(128) DEFAULT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_users_email (email),
  KEY idx_users_oauth (oauth_provider, oauth_provider_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS folders (
  id BIGINT NOT NULL AUTO_INCREMENT,
  color VARCHAR(24) DEFAULT NULL,
  created_at DATETIME(6) NOT NULL,
  name VARCHAR(120) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  owner_id BIGINT NOT NULL,
  parent_id BIGINT DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_folders_owner (owner_id),
  KEY idx_folders_owner_parent (owner_id, parent_id),
  CONSTRAINT fk_folders_owner FOREIGN KEY (owner_id) REFERENCES users (id),
  CONSTRAINT fk_folders_parent FOREIGN KEY (parent_id) REFERENCES folders (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS documents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  description VARCHAR(500) DEFAULT NULL,
  display_name VARCHAR(255) NOT NULL,
  extension VARCHAR(20) NOT NULL,
  mime_type VARCHAR(150) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  sha256_checksum VARCHAR(64) NOT NULL,
  size_bytes BIGINT NOT NULL,
  starred BIT(1) NOT NULL DEFAULT b'0',
  storage_key VARCHAR(255) NOT NULL,
  storage_provider VARCHAR(20) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  folder_id BIGINT DEFAULT NULL,
  owner_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_documents_storage_key (storage_key),
  KEY idx_documents_owner (owner_id),
  KEY idx_documents_owner_folder (owner_id, folder_id),
  KEY idx_documents_owner_created (owner_id, created_at),
  CONSTRAINT fk_documents_folder FOREIGN KEY (folder_id) REFERENCES folders (id),
  CONSTRAINT fk_documents_owner FOREIGN KEY (owner_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS document_shares (
  id BIGINT NOT NULL AUTO_INCREMENT,
  access_count BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) DEFAULT NULL,
  last_accessed_at DATETIME(6) DEFAULT NULL,
  permission ENUM('DOWNLOAD', 'VIEW') NOT NULL,
  revoked BIT(1) NOT NULL DEFAULT b'0',
  share_token VARCHAR(128) DEFAULT NULL,
  share_type ENUM('LINK', 'USER') NOT NULL,
  document_id BIGINT NOT NULL,
  shared_by_user_id BIGINT NOT NULL,
  shared_with_user_id BIGINT DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_shares_token (share_token),
  KEY idx_shares_document (document_id),
  KEY idx_shares_shared_with (shared_with_user_id),
  KEY idx_shares_shared_by (shared_by_user_id),
  CONSTRAINT fk_shares_document FOREIGN KEY (document_id) REFERENCES documents (id),
  CONSTRAINT fk_shares_shared_by FOREIGN KEY (shared_by_user_id) REFERENCES users (id),
  CONSTRAINT fk_shares_shared_with FOREIGN KEY (shared_with_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS refresh_tokens (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  ip_address VARCHAR(64) DEFAULT NULL,
  revoked BIT(1) NOT NULL DEFAULT b'0',
  token_hash VARCHAR(64) NOT NULL,
  user_agent VARCHAR(255) DEFAULT NULL,
  user_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_refresh_token_hash (token_hash),
  KEY idx_refresh_user (user_id),
  CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS email_verifications (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  token_hash VARCHAR(64) NOT NULL,
  used BIT(1) NOT NULL DEFAULT b'0',
  user_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_email_verify_hash (token_hash),
  KEY idx_email_verify_user (user_id),
  CONSTRAINT fk_email_verify_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS password_reset_tokens (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_at DATETIME(6) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  token_hash VARCHAR(64) NOT NULL,
  used BIT(1) NOT NULL DEFAULT b'0',
  user_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_pwd_reset_hash (token_hash),
  KEY idx_pwd_reset_user (user_id),
  CONSTRAINT fk_pwd_reset_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_logs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  action ENUM(
    'DOCUMENT_DELETED',
    'DOCUMENT_DOWNLOADED',
    'DOCUMENT_MOVED',
    'DOCUMENT_PREVIEWED',
    'DOCUMENT_RENAMED',
    'DOCUMENT_SHARED',
    'DOCUMENT_STARRED',
    'DOCUMENT_UPLOADED',
    'EMAIL_VERIFIED',
    'FOLDER_CREATED',
    'FOLDER_DELETED',
    'FOLDER_RENAMED',
    'PASSKEY_REGISTERED',
    'PASSKEY_REMOVED',
    'PASSWORD_CHANGED',
    'PASSWORD_RESET',
    'PROFILE_UPDATED',
    'SHARE_ACCESSED',
    'SHARE_REVOKED',
    'TWO_FACTOR_DISABLED',
    'TWO_FACTOR_ENABLED',
    'USER_LOGIN',
    'USER_LOGOUT',
    'USER_REGISTERED'
  ) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  details VARCHAR(500) DEFAULT NULL,
  document_id BIGINT DEFAULT NULL,
  document_name VARCHAR(255) DEFAULT NULL,
  folder_id BIGINT DEFAULT NULL,
  ip_address VARCHAR(64) DEFAULT NULL,
  user_agent VARCHAR(255) DEFAULT NULL,
  user_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  KEY idx_activity_user_created (user_id, created_at),
  KEY idx_activity_document (document_id),
  CONSTRAINT fk_activity_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS webauthn_credentials (
  id BIGINT NOT NULL AUTO_INCREMENT,
  algorithm INT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  credential_id VARCHAR(512) NOT NULL,
  label VARCHAR(100) NOT NULL,
  last_used_at DATETIME(6) DEFAULT NULL,
  public_key_cose TEXT NOT NULL,
  signature_count BIGINT NOT NULL DEFAULT 0,
  transports VARCHAR(255) DEFAULT NULL,
  user_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_webauthn_credential_id (credential_id),
  KEY idx_webauthn_user (user_id),
  CONSTRAINT fk_webauthn_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
