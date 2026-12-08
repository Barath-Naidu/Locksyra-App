# Locksyra — REST API Reference

**Locksyra — Your Documents. Your Control. Your Security.**

Base URL: `/api`  
Authentication: `Authorization: Bearer <accessToken>` (unless marked Public)

---

## Health & Home
- `GET /` *(Public)* — Returns `"Welcome to Locksyra — Your Documents. Your Control. Your Security."`
- `GET /api/health` *(Public)* — Service status (`"service": "locksyra"`), storage provider, and OAuth status.

## Authentication (`/api/auth`)
- `POST /api/auth/register` *(Public, Rate-limited)* — Create user account and issue JWT + refresh token.
- `POST /api/auth/login` *(Public, Rate-limited)* — Authenticate with email + password. Returns `{ requiresTwoFactor, mfaToken }` if 2FA is enabled.
- `POST /api/auth/2fa/verify-login` *(Public, Rate-limited)* — Complete login with `mfaToken` + 6-digit TOTP `code`.
- `POST /api/auth/refresh` *(Public)* — Rotate refresh token and issue new access + refresh token pair.
- `POST /api/auth/logout` *(Public)* — Revoke refresh token.
- `POST /api/auth/verify-email` *(Public)* — Verify email with `{ token }`.
- `POST /api/auth/resend-verification` *(Auth)* — Resend email verification link.
- `POST /api/auth/forgot-password` *(Public, Rate-limited)* — Dispatch password reset email.
- `POST /api/auth/reset-password` *(Public)* — Reset password using `{ token, newPassword }`.
- `POST /api/auth/oauth/google` *(Public)* — Verify Google ID token (`{ idToken }`) and sign in.
- `POST /api/auth/webauthn/login/options` *(Public)* — Start passkey assertion challenge.
- `POST /api/auth/webauthn/login/verify` *(Public)* — Verify WebAuthn assertion and issue JWT.

## User & Security Settings (`/api/users`)
- `GET /api/users/me` — Get current user profile and storage quota.
- `PUT /api/users/me` — Update `fullName` and `avatarUrl`.
- `PUT /api/users/me/password` — Change or set account password.
- `POST /api/users/me/2fa/setup` — Generate Base32 TOTP secret and `otpauth://` QR URI.
- `POST /api/users/me/2fa/enable` — Verify 6-digit code and enable 2FA.
- `POST /api/users/me/2fa/disable` — Verify 6-digit code and disable 2FA.
- `GET /api/users/me/passkeys` — List registered WebAuthn passkeys.
- `POST /api/users/me/passkeys/register/options` — Start passkey registration ceremony.
- `POST /api/users/me/passkeys/register/verify` — Attest and store new passkey.
- `DELETE /api/users/me/passkeys/{id}` — Remove passkey.
- `GET /api/users/me/sessions` — List active refresh-token sessions (user-agent, IP, expiration).
- `DELETE /api/users/me/sessions/{id}` — Revoke a specific session.
- `POST /api/users/me/sessions/revoke-all` — Revoke all active refresh tokens.

## Dashboard (`/api/dashboard`)
- `GET /api/dashboard` — Returns total documents, total folders, active shares, storage used/quota, recent documents, and recent activity.

## Folders (`/api/folders`)
- `GET /api/folders?parentId=&rootOnly=` — List folders for authenticated user.
- `GET /api/folders/{id}` — Get folder details.
- `POST /api/folders` — Create folder (`{ name, parentId, color }`).
- `PUT /api/folders/{id}` — Rename/recolor folder.
- `DELETE /api/folders/{id}?force=false` — Delete folder (pass `force=true` to recursively delete contents and reclaim storage quota).

## Documents (`/api/documents`)
- `POST /api/documents/upload` *(multipart/form-data)* — Upload `file` (+ optional `folderId`, `description`). Validates extension, MIME, magic bytes, and user quota.
- `GET /api/documents?q=&folderId=&rootOnly=&type=&starred=&sortBy=&sortDir=&page=&size=` — Paginated search, filter, and sort.
- `GET /api/documents/{id}` — Document metadata (owner or active shared recipient).
- `GET /api/documents/{id}/activity` — Document-specific activity log (owner only).
- `GET /api/documents/{id}/download` — Stream attachment download (owner or `DOWNLOAD` share).
- `GET /api/documents/{id}/preview` — Stream inline preview for PDF, JPG, PNG, TXT (owner or active share).
- `PATCH /api/documents/{id}/rename` — Update `displayName` and `description` (owner only).
- `PATCH /api/documents/{id}/move` — Move document to `folderId` or `null` for root (owner only).
- `PATCH /api/documents/{id}/star` — Toggle starred flag (owner only).
- `DELETE /api/documents/{id}` — Delete document, shares, and object binary; reclaim quota (owner only).

## Sharing (`/api/shares`)
- `POST /api/shares/user` — Share document with registered user by email (`VIEW` or `DOWNLOAD`, optional `expiresInHours`).
- `POST /api/shares/link` — Create expiring cryptographic share link.
- `GET /api/shares/document/{documentId}` — List active shares for a document.
- `GET /api/shares/sent` — List shares created by current user.
- `GET /api/shares/received` — List active documents shared with current user.
- `DELETE /api/shares/{shareId}` — Revoke share access.
- `GET /api/shares/public/{token}` *(Public, Rate-limited)* — Public share metadata.
- `GET /api/shares/public/{token}/preview` *(Public, Rate-limited)* — Inline preview via share token.
- `GET /api/shares/public/{token}/download` *(Public, Rate-limited)* — Download via share token (requires `DOWNLOAD` permission).

## Activity (`/api/activity`)
- `GET /api/activity?action=&page=&size=` — Paginated audit log for authenticated user.
