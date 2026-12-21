# Doghood

Mobile-first superapp for dog owners in the CIS. Development is staged; the
repository currently contains **slice 0 (foundation/app shell) and slice 2
(auth, owner profile, city/locale)**. See `Doghood_Full_TZ_Superapp_2026.docx`
(source of truth) and `Doghood_OpenCode_Master_Prompt_2026.md` (working rules).
Product decisions that are not made yet are listed in
[docs/open-questions.md](docs/open-questions.md).

## Prerequisites

- Java 21 (Temurin recommended), Docker Desktop with Compose v2, Node.js 24, npm.
- Docker must be running for backend integration tests (Testcontainers/PostGIS).
- Windows: use `npm.cmd`/`npx.cmd` (or PowerShell with execution policy allowing
  npm scripts). Java installed via winget may not be on PATH in the current
  terminal; restart the terminal or set `JAVA_HOME`.

## Local run

```bash
# Windows PowerShell: Copy-Item .env.example .env
cp .env.example .env
docker compose up -d

# backend (http://localhost:8080)
cd backend && ./mvnw spring-boot:run

# frontend (http://localhost:3000)
cd frontend && npm install && npm run dev
```

Health check: `curl http://localhost:8080/api/v1/health`
OpenAPI JSON: `http://localhost:8080/api/v1/api-docs`
MinIO console: `http://localhost:9001`

## Implemented API

| Method | Path | Auth | Purpose |
| --- | --- | --- | --- |
| GET | `/api/v1/health` | no | Liveness probe |
| POST | `/api/v1/auth/register` | no | Create account + owner profile |
| POST | `/api/v1/auth/login` | no | Issue an opaque 12-hour bearer token |
| POST | `/api/v1/auth/logout` | yes | Revoke current session |
| GET | `/api/v1/cities` | yes | Selectable cities (currently one labeled demo city) |
| GET | `/api/v1/me` | yes | Current owner profile |
| PATCH | `/api/v1/me/onboarding` | yes | Save city and locale |

Example:

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"owner@example.com","password":"Sup3rSecret!"}'
```

Use the returned `token` as `Authorization: Bearer <token>`. In the browser the
token is kept only in React memory — no localStorage, no cookie. A page reload
therefore signs the user out; this is an intentional stage-2 limitation until
the product auth decision is made.

## Checks

```bash
cd backend && ./mvnw verify        # unit, web slice and Testcontainers integration tests
cd frontend && npm run lint
cd frontend && npm run typecheck
cd frontend && npm run build
cd frontend && npm test            # E2E: mobile + desktop viewports
```

CI runs the same checks on push and PR (`.github/workflows/ci.yml`). GitHub
runners provide Docker for the Testcontainers tests.

## Structure

```text
backend/    Spring Boot modular monolith (Java 21), Flyway, PostgreSQL/PostGIS
frontend/   Next.js + TypeScript PWA, design system, app shell and auth flow
docs/       Architecture decisions and open questions
docker-compose.yml   Local Postgres/PostGIS + MinIO
```

## Current state / limits

- Working: dev infrastructure, health endpoint, unified error format, Flyway
  migrations, PostGIS, Spring Security with hashed opaque bearer sessions,
  owner profile with city/locale onboarding, and a mobile-first PWA flow.
- Not implemented yet: pets, household, health, reminders, places, moderation,
  lost pets, social flow, notifications, billing.
- No invented places, reviews, clinics, ratings or real-user activity are seeded.
  The only city is explicitly `demo=true` and labeled as such in the UI.
- Slice-2 technical assumptions (not final product decisions): email/password
  with BCrypt, opaque 12-hour session stored as SHA-256 hash, only `ru` locale.
  These are recorded in [docs/open-questions.md](docs/open-questions.md).
- `OPEN QUESTION`: pilot city, map provider, MVP social scenario, moderation
  rules, final auth method, additional locales, demo fixtures policy, retention
  policy, and S3 provider for deployment (local dev uses an unmaintained legacy
  MinIO image because official public images were unavailable on 2026-12-21).
