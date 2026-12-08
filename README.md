# Locksyra

**Your Documents. Your Control. Your Security.**

A production-ready full-stack document management and secure sharing platform built with **Java 25**, **Spring Boot 4**, **Spring Security 7**, **MySQL 9**, **AWS S3 / Private Local Storage**, and **React + TypeScript + Tailwind CSS**.

---

## Key Features

- **Authentication & Identity**
  - User registration and login with BCrypt password hashing (cost factor 12)
  - Stateless JWT access tokens (15m) + SHA-256 hashed rotating refresh tokens (7d)
  - Active session listing & individual/global session revocation
  - Email verification & password reset tokens (Resend API, SMTP, or Dev Log)
  - Two-Factor Authentication (RFC 6238 TOTP with QR setup)
  - WebAuthn / FIDO2 Passkey registration and sign-in
  - Google OAuth2 ID token authentication (`GOOGLE_CLIENT_ID`)
- **Document & Folder Vault**
  - Upload with real-time progress bar, magic-byte file signature validation, MIME verification, and per-user storage quota enforcement
  - Supported formats: `PDF`, `DOC`, `DOCX`, `XLS`, `XLSX`, `PPT`, `PPTX`, `JPG`, `JPEG`, `PNG`, `TXT` (up to 25 MB per file)
  - Inline previewer for PDF, images, and text; SHA-256 checksum integrity tracking
  - Nested folders, breadcrumbs, rename, move, star, search, type filter, sort, and pagination
- **Secure Sharing & Auditing**
  - Share with registered users (`VIEW` only vs `DOWNLOAD` permissions)
  - Expiring cryptographic share links with access counters and instant revocation
  - Complete activity audit log across logins, uploads, downloads, previews, and share events
  - Bounded sliding-window rate limiting on authentication and public share endpoints

---

## Project Structure

```text
secure-vault/
├── src/main/java/secure_vault/
│   ├── config/          # SecurityConfig (JWT, CORS, BCrypt, HTTP security headers)
│   ├── controller/      # REST API controllers
│   ├── dto/             # Validated Java record DTOs
│   ├── entity/          # JPA entities (9 normalized tables)
│   ├── exception/       # GlobalExceptionHandler & typed ApiExceptions
│   ├── repository/      # Spring Data JPA repositories (optimized JOIN FETCH & grouped counts)
│   ├── security/        # JwtService, JwtAuthenticationFilter, RateLimitService
│   ├── service/         # Auth, User, Folder, Document, Share, WebAuthn, Mail, Activity
│   ├── storage/         # StorageService (LocalStorageService & S3StorageService)
│   └── util/            # FileValidationUtil, TotpUtil, HashUtil, ClientMetadataUtil
├── frontend/            # React + TypeScript + Vite + Tailwind CSS application
│   ├── e2e/             # Playwright end-to-end user journey tests
│   └── src/             # Code-split pages, components, contexts, Vitest tests
├── docs/
│   ├── API.md           # Full REST API documentation
│   └── schema.sql       # MySQL production schema reference
├── Dockerfile           # Production multi-stage Java 25 container
├── .env.example         # Backend environment variable template
└── pom.xml
```

---

## Local Development Setup

### Prerequisites
- Java JDK 25+
- Apache Maven 3.10+
- Node.js 20+ & npm
- MySQL 8+ / 9+ running locally with database `secure_vault`

### 1. Configure Environment Variables
Copy `.env.example` to `.env` in the project root and set your database credentials and JWT secret:
```bash
cp .env.example .env
```
Spring Boot automatically imports `.env` via `spring.config.import: optional:file:.env[.properties]`. `.env` is gitignored and never committed.

### 2. Run Backend
```bash
mvn spring-boot:run
```
Backend runs on `http://localhost:8080`.

### 3. Run Frontend
```bash
cd frontend
npm install
npm run dev
```
Frontend runs on `http://localhost:5173` and proxies `/api/*` to `http://localhost:8080`.

---

## Running Tests & Production Builds

### Backend Unit, Repository, Security & Integration Tests
```bash
mvn clean test
```

### Frontend Unit Tests & Production Build
```bash
cd frontend
npm test
npm run build
```

### Playwright Full End-to-End Tests
With backend (`8080`) and frontend (`5173`) running:
```bash
cd frontend
npm run test:e2e
```

---

## Production Deployment Checklist (₹0 / $0 Free Architecture)

1. **Database (TiDB Cloud Starter — MySQL-Compatible)**: Automatic via **Flyway** ([V1__initial_schema.sql](file:///Users/barath/Downloads/secure-vault/src/main/resources/db/migration/V1__initial_schema.sql)) when running with `SPRING_PROFILES_ACTIVE=prod` (`hibernate.ddl-auto: validate`, `flyway.baseline-on-migrate: true`). Use SSL JDBC URL (`useSSL=true&enabledTLSProtocols=TLSv1.2,TLSv1.3`).
2. **Private Storage (Supabase Storage S3-Compatible Private Bucket)**:
   - Create a private bucket named `locksyra-documents` (Public access OFF).
   - Set `APP_STORAGE_PROVIDER=s3`, `SUPABASE_S3_ENDPOINT`, `SUPABASE_S3_REGION`, `SUPABASE_S3_BUCKET=locksyra-documents`, `SUPABASE_S3_ACCESS_KEY_ID`, `SUPABASE_S3_SECRET_ACCESS_KEY`, and `APP_STORAGE_S3_PATH_STYLE=true`.
3. **Email (Resend Free Tier)**:
   - Set `APP_MAIL_PROVIDER=resend`, `RESEND_API_KEY`, and `APP_MAIL_FROM=onboarding@resend.dev` (delivers to your own Resend email without a custom domain, or your verified domain for external users).
4. **Backend Hosting (Render Free Web Service via Docker)**:
   - Deploy using the root [Dockerfile](file:///Users/barath/Downloads/secure-vault/Dockerfile) and [render.yaml](file:///Users/barath/Downloads/secure-vault/render.yaml) (tuned for 512 MB RAM, `/api/health` health check).
   - Set all environment variables from `.env.example` (`JWT_SECRET`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_FRONTEND_URL`, `APP_CORS_ALLOWED_ORIGINS`, `APP_WEBAUTHN_RP_ID`, `APP_WEBAUTHN_RP_ORIGINS`).
5. **Frontend Hosting (Vercel Hobby)**:
   - Set Root Directory to `frontend`, Build Command `npm run build`, Output Directory `dist`.
   - Set `VITE_API_BASE_URL` to your deployed Render backend URL and optional `VITE_GOOGLE_CLIENT_ID`.
   - `frontend/vercel.json` handles SPA client-side routing rewrites automatically.
