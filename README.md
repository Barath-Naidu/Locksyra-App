# 🔐 LOCKSYRA

\<p align="center">
&#x20; \<img src="[https://img.shields.io/badge/LOCKSYRA-Secure%20Document%20Vault-8B5CF6?style=for-the-badge&labelColor=0B1120](https://img.shields.io/badge/LOCKSYRA-Secure%20Document%20Vault-8B5CF6?style=for-the-badge\&labelColor=0B1120)" alt="Locksyra"/>
\</p>

\<h3 align="center">Your Documents. Your Control. Your Security.\</h3>

\<p align="center">
&#x20; A full-stack document management and secure sharing platform built to protect, organize, and manage digital documents.
\</p>

\<p align="center">   \<a href="[https://locksyra.vercel.app](https://locksyra.vercel.app)">\<strong>Live Application ↗\</strong>\</a> \&nbsp;·\&nbsp;   \<a href="[https://github.com/Barath-Naidu/locksyra](https://github.com/Barath-Naidu/locksyra)">\<strong>Source Code ↗\</strong>\</a> \</p>

\<p align="center">   \<img src="[https://img.shields.io/badge/Java-25-ED8B00?style=flat-square&logo=openjdk&logoColor=white](https://img.shields.io/badge/Java-25-ED8B00?style=flat-square\&logo=openjdk\&logoColor=white)"/>   \<img src="[https://img.shields.io/badge/Spring%20Boot-4.x-6DB33F?style=flat-square&logo=springboot&logoColor=white](https://img.shields.io/badge/Spring%20Boot-4.x-6DB33F?style=flat-square\&logo=springboot\&logoColor=white)"/>   \<img src="[https://img.shields.io/badge/React-19-61DAFB?style=flat-square&logo=react&logoColor=black](https://img.shields.io/badge/React-19-61DAFB?style=flat-square\&logo=react\&logoColor=black)"/>   \<img src="[https://img.shields.io/badge/TypeScript-3178C6?style=flat-square&logo=typescript&logoColor=white](https://img.shields.io/badge/TypeScript-3178C6?style=flat-square\&logo=typescript\&logoColor=white)"/>   \<img src="[https://img.shields.io/badge/MySQL-Compatible-4479A1?style=flat-square&logo=mysql&logoColor=white](https://img.shields.io/badge/MySQL-Compatible-4479A1?style=flat-square\&logo=mysql\&logoColor=white)"/>   \<img src="[https://img.shields.io/badge/License-Private-lightgrey?style=flat-square](https://img.shields.io/badge/License-Private-lightgrey?style=flat-square)"/> \</p>

---

## ◈ Overview

**Locksyra** is a secure document management application that combines modern authentication, private cloud storage, and controlled document sharing.

Users can upload and organize documents, preview supported file formats, manage folders, and securely share files with other registered users.

The platform is built with a Java Spring Boot backend and a React + TypeScript frontend, with security and privacy considered throughout the application.

## ✦ Core Features

### 01. Authentication & Identity

- User registration and login with BCrypt password hashing.
- Stateless JWT authentication with short-lived access tokens.
- SHA-256 hashed refresh tokens with token rotation.
- Active session management and session revocation.
- Email verification and password reset workflows.
- TOTP-based Two-Factor Authentication (RFC 6238).
- WebAuthn / FIDO2 passkey registration and authentication.
- Google OAuth2 ID token authentication support.

### 02. Document & Folder Management

- Secure document uploads with real-time progress.
- Magic-byte file signature and MIME type validation.
- Per-user storage quota enforcement.
- Support for PDF, Word, Excel, PowerPoint, images, and text files.
- Maximum file size: **25 MB per file**.
- Inline preview for PDFs, images, and text files.
- SHA-256 checksum integrity tracking.
- Nested folders and breadcrumb navigation.
- Rename, move, star, search, sort, filter, and pagination.

### 03. Secure Sharing & Auditing

- Share documents with registered users.
- Permission-based access: `VIEW` and `DOWNLOAD`.
- Cryptographically generated expiring share links.
- Share-link access counters and instant revocation.
- Activity logs for authentication and document operations.
- Bounded sliding-window rate limiting for sensitive endpoints.

## ◈ Technology Stack

| Layer               | Technologies                            |
| ------------------- | --------------------------------------- |
| Backend             | Java 25, Spring Boot 4, Spring Security |
| ORM & Persistence   | Spring Data JPA, Hibernate              |
| Frontend            | React 19, TypeScript, Vite              |
| UI Styling          | Tailwind CSS                            |
| Database            | MySQL-compatible TiDB Cloud             |
| File Storage        | Supabase S3-compatible private storage  |
| Authentication      | JWT, BCrypt, TOTP, WebAuthn             |
| Email               | Resend API                              |
| Database Migrations | Flyway                                  |
| Testing             | JUnit, Mockito, Vitest, Playwright      |
| Build Tools         | Maven, npm                              |
| Deployment          | Render, Vercel                          |

## ◈ Application Architecture

```text
                    ┌────────────────────────┐
                    │       USER             │
                    └───────────┬────────────┘
                                │
                                ▼
                    ┌────────────────────────┐
                    │     REACT FRONTEND     │
                    │  TypeScript + Vite     │
                    │     Tailwind CSS       │
                    └───────────┬────────────┘
                                │
                           REST API
                                │
                                ▼
                    ┌────────────────────────┐
                    │    SPRING BOOT API     │
                    │                        │
                    │   Spring Security      │
                    │   JWT Authentication   │
                    │   Business Services    │
                    │   REST Controllers     │
                    └───────────┬────────────┘
                                │
                 ┌──────────────┼──────────────┐
                 │              │              │
                 ▼              ▼              ▼
          ┌────────────┐ ┌────────────┐ ┌────────────┐
          │ TiDB Cloud │ │  Supabase  │ │   Resend   │
          │  Database  │ │  Storage   │ │   Email    │
          └────────────┘ └────────────┘ └────────────┘
```

**Architecture overview:**

- React communicates with the backend through REST APIs.
- Spring Security protects authenticated endpoints.
- TiDB stores application data and document metadata.
- Supabase private storage stores uploaded document objects.
- Resend handles configured email workflows.

## ◈ Project Structure

```text
locksyra/
│
├── src/
│   ├── main/
│   │   ├── java/secure_vault/
│   │   │   ├── config/        # Application and security configuration
│   │   │   ├── controller/    # REST API endpoints
│   │   │   ├── dto/           # Request and response DTOs
│   │   │   ├── entity/        # JPA entities
│   │   │   ├── exception/     # Global exception handling
│   │   │   ├── repository/    # Data access layer
│   │   │   ├── security/      # JWT and rate limiting
│   │   │   ├── service/       # Application business logic
│   │   │   ├── storage/       # Local and S3 storage
│   │   │   └── util/          # Validation and security utilities
│   │   └── resources/
│   │       └── db/migration/  # Flyway migrations
│   │
│   ├── test/                  # Backend tests
│   │
│   ├── frontend/
│   │   ├── e2e/               # Playwright tests
│   │   └── src/
│   │       ├── components/
│   │       ├── contexts/
│   │       ├── pages/
│   │       └── __tests__/
│   │
│   ├── docs/
│   │   ├── API.md
│   │   └── schema.sql
│   │
│   ├── Dockerfile
│   ├── .env.example
│   └── pom.xml
```

## ◈ Local Development

### Prerequisites

- Java JDK 25+
- Apache Maven 3.10+
- Node.js 20+ and npm
- MySQL 8+ / 9+ compatible database

### 1. Clone the repository

```bash
git clone https://github.com/Barath-Naidu/locksyra.git
cd locksyra
```

### 2. Configure environment variables

Create your local environment file:

```bash
cp .env.example .env
```

Configure the required database credentials, JWT secret, and other application settings.

Spring Boot imports the optional `.env` file through its configuration settings.

**Important:** Never commit `.env` files, passwords, API keys, or private credentials.

### 3. Start the backend

From the project root:

```bash
mvn spring-boot:run
```

Backend:

`http://localhost:8080`

### 4. Start the frontend

Open another terminal:

```bash
cd frontend
npm install
npm run dev
```

Frontend:

`http://localhost:5173`

The Vite development configuration handles API proxying to the local backend.

## ◈ Testing & Build

### Backend tests

```bash
mvn clean test
```

### Frontend tests

```bash
cd frontend
npm test
```

### Frontend production build

```bash
npm run build
```

### End-to-end tests

Start the backend and frontend, then run:

```bash
cd frontend
npm run test:e2e
```

## ◈ Deployment Architecture

Locksyra uses a free-tier deployment setup for its portfolio demonstration.

| Service      | Platform   | Purpose                              |
| ------------ | ---------- | ------------------------------------ |
| Frontend     | Vercel     | React application hosting            |
| Backend      | Render     | Spring Boot API hosting              |
| Database     | TiDB Cloud | MySQL-compatible database            |
| File Storage | Supabase   | Private S3-compatible object storage |
| Email        | Resend     | Email delivery                       |

### Production configuration

**Database — TiDB Cloud**

- MySQL-compatible database.
- SSL-enabled JDBC connection.
- Flyway-managed schema migrations.

**Private file storage — Supabase**

- Private bucket: `locksyra-documents`.
- S3-compatible API integration.
- Configurable storage provider.

**Backend — Render**

- Docker-based deployment.
- Production Spring profile.
- `/api/health` health-check endpoint.

**Frontend — Vercel**

- Root directory: `frontend`.
- Build command: `npm run build`.
- Output directory: `dist`.
- Production API URL configured using `VITE_API_BASE_URL`.

\<details>
\<summary>\<strong>Important deployment notes\</strong>\</summary>

- Configure secrets as environment variables in the hosting dashboard, not in source code.
- Render's free backend may sleep after inactivity, resulting in a cold-start delay.
- Resend's unverified test sender has recipient restrictions. External email delivery requires an appropriately verified domain.
- The deployment uses private Supabase object storage rather than a public document bucket.

\</details>

## ◈ Security Approach

Security is implemented across multiple application layers:

| Security Area               | Implementation                     |
| --------------------------- | ---------------------------------- |
| Password Protection         | BCrypt                             |
| API Authentication          | JWT                                |
| Refresh Token Protection    | SHA-256 hashing and rotation       |
| Multi-Factor Authentication | TOTP                               |
| Passwordless Authentication | WebAuthn / Passkeys                |
| File Integrity              | SHA-256 checksums                  |
| File Validation             | Magic-byte and MIME checks         |
| Access Control              | Ownership and sharing permissions  |
| API Protection              | Rate limiting and security headers |
| Storage                     | Private object storage             |

## ◈ Project Goals & Learning Outcomes

Locksyra was developed to bring together practical full-stack engineering concepts in one application.

Key areas of implementation and learning:

- Designing and developing RESTful APIs.
- Implementing authentication and authorization workflows.
- Managing relational data using Spring Data JPA.
- Integrating external storage and email services.
- Building a responsive React application.
- Writing unit, integration, and end-to-end tests.
- Configuring cloud deployment and environment variables.

## ◈ Developer

\<p align="center">   \<strong>BARATH NAIDU\</strong>\<br/>   Java Full Stack Developer \</p>

\<p align="center">
&#x20; \<a href="[https://github.com/Barath-Naidu](https://github.com/Barath-Naidu)">GitHub\</a> \&nbsp;·\&nbsp;
&#x20; \<a href="[https://locksyra.vercel.app](https://locksyra.vercel.app)">Live Project\</a>
\</p>

---

\<p align="center">
&#x20; \<strong>LOCKSYRA\</strong>\<br/>
&#x20; Your Documents. Your Control. Your Security.
\</p>

\<p align="center">
&#x20; \<sub>Designed and developed with a focus on privacy, security, and usability.\</sub>
\</p>
