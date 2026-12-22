# Architecture (ADR-0001, accepted for slice 0; updated for slice 5)

## Shape

Modular monolith: one Spring Boot application, one PostgreSQL+PostGIS database,
one S3-compatible bucket, one Next.js PWA. No microservices in MVP.

## Boundaries

Implemented:

- `identity` — opaque bearer sessions (SHA-256 token hashes), Spring Security.
- `owner-profile` — owner profile, city/locale onboarding.
- `pets` — owner-only dog CRUD, optional profile photo, opt-in public dog card.
- `attachments` — private S3-compatible storage, upload signature/size checks,
  signed download URLs, cleanup on replace/delete.
- `health` — private owner health journal entries with optional attachments.
- `reminders` — city-time-zone reminders, recurrence and completion history.
- `places` — fixed category taxonomy, place cards, controlled attributes and
  PostGIS nearby search (`V5__places.sql`). Uses `geography(Point,4326)` with a
  GIST index for `ST_DWithin`/`ST_Distance`; `pg_trgm` GIN indexes support
  escaped `ILIKE` name/address search. The domain model has no map-vendor
  dependency. Five explicitly demo places are seeded idempotently only into the
  demo city when `doghood.places.demo-fixtures-enabled` (env
  `DOG_PLACES_DEMO_FIXTURES`) is true; when false they are not seeded and any
  existing demo rows stay hidden from public search/detail.

Cross-module access goes through ports/services and checks ownership on the
server:

- `pets` owns `Dog` and exposes `DogAccessService` (read-only owned-dog checks)
  and `DogPhotoGateway` (implemented by `attachments.AttachmentService`).
- `attachments` owns `Attachment` metadata/storage and listens to
  `DogDeletingEvent` to delete stored objects after a dog is removed.
- `health` and `reminders` depend on `DogAccessService`; they do not reach into
  `pets` repositories.
- `places` owns `Place`, `PlaceCategory`, `PlaceAttribute` and its search SQL;
  it reads cities only for the demo seeder. `identity` city rows gained nullable
  `center_lat`/`center_lon`; the demo city center is a search fallback anchor,
  not a pilot-city decision.
- The dog's `photo_attachment_id` is optional with `ON DELETE SET NULL`; profile
  photos and health attachments are distinguished by `AttachmentPurpose` so one
  purpose cannot be used in the other flow.

Planned, not yet implemented: `household` sharing, place suggestions/moderation
queue (slice 6), `place-reviews`, `community`, `walk-events`, `lost-pets`,
`services`, `moderation`, `notifications`. `billing` is later only. The domain
model will not depend on a map vendor. Future household sharing must extend the
same server-side access checks instead of adding client-side visibility rules.

## Technology decisions

| Concern | Choice | Reason |
| --- | --- | --- |
| Frontend | Next.js 16.5.3, React 19.3.1, TypeScript 5.9 | App Router, PWA-ready, single codebase |
| Backend | Spring Boot 4.2.1, Java 21 (Temurin) | LTS, mature ecosystem |
| Database | PostgreSQL 16 + PostGIS 3.4 | Geo search/radius with spatial indexes |
| Migrations | Flyway | Versioned schema from day one |
| Storage | S3-compatible API (AWS SDK v2); MinIO locally | Private objects + short-lived signed URLs |
| API docs | springdoc OpenAPI at `/api/v1/api-docs` | Contract stays close to code |
| Local infra | Docker Compose | One command to run dependencies |
| CI | GitHub Actions | Lint/test/build on every PR |

## Privacy and security defaults

- Tokens and private documents are never logged; storage keys and original
  filenames are not exposed in API responses.
- Uploaded files are checked by magic bytes, not client MIME type or filename.
  Profile photos are images only; health attachments may also be PDF. Limits are
  10 MB per file.
- Objects are private; read access is granted only after server-side ownership
  and visibility checks, using signed URLs with a 5-minute TTL.
- Public dog cards are opt-in; the response contains only name, photo, breed,
  sex and age in months. Missing and hidden cards both return `404 dog_not_found`.
- Health records are private to the owner and are not diagnoses or dosages.
- Place endpoints require authentication in slice 5; anonymous public read
  access and rate limiting remain open. Exact browser geolocation is requested
  only on explicit click, sent only as search coordinates and never stored or
  logged. Places are visible only in public statuses; `NEEDS_REVIEW` and
  `REJECTED` (and disabled demo rows) return the same `404 place_not_found`.
- No map tiles or geocoding provider is embedded. The external route action on
  place details stays disabled unless `NEXT_PUBLIC_ROUTE_URL_TEMPLATE` is set
  with `{lat}`/`{lon}` placeholders; the provider choice is an open question.
- Antivirus scanning, photo moderation, EXIF stripping, account export and
  notification delivery are not implemented yet and remain open questions.

## Non-goals for MVP

GPS tracking and route history, telemedicine/diagnoses, payments and marketplace,
fake places/reviews, full messenger, AI recommendations.

## Verification rule

Nothing is called "working" unless the actual command was run and its result is
reported in the task summary.
