# Architecture (ADR-0001, accepted for slice 0; updated for slice 2)

## Shape

Modular monolith: one Spring Boot application, one PostgreSQL+PostGIS database,
one S3-compatible bucket, one Next.js PWA. No microservices in MVP.

## Boundaries

Implemented in slices 2–3: `identity` (opaque bearer sessions), `owner-profile`
(city/locale onboarding), and `pets` (owner-only dog profiles). Planned, not yet
implemented: `pets household sharing`, `household`, `health`, `reminders`,
`attachments`, `places`, `place-reviews`, `community`, `walk-events`,
`lost-pets`, `services`, `moderation`, `notifications`. `billing` — later only.

Every module will expose DTO + service interfaces to other modules. Access to
pets, health events and attachments will be checked server-side through
`pets/household` permissions. The domain model will not depend on a map vendor.

## Technology decisions

| Concern | Choice | Reason |
| --- | --- | --- |
| Frontend | Next.js 16.5.3, React 19.3.1, TypeScript 5.9 | App Router, PWA-ready, single codebase |
| Backend | Spring Boot 4.2.1, Java 21 (Temurin) | Matches ТЗ; long-term support |
| Database | PostgreSQL 16 + PostGIS 3.4 | Geo search/radius with spatial indexes |
| Migrations | Flyway | Versioned schema from day one |
| Storage | MinIO locally, S3-compatible API | Signed URLs for private attachments |
| API docs | springdoc OpenAPI at `/api/v1/api-docs` | Contract stays close to code |
| Local infra | Docker Compose | One command to run dependencies |
| CI | GitHub Actions | Lint/test/build on every PR |

## Non-goals for MVP

GPS tracking and route history, telemedicine/diagnoses, payments and marketplace,
fake places/reviews, full messenger, AI recommendations.

## Verification rule

Nothing is called "working" unless the actual command was run and its result is
reported in the task summary.
