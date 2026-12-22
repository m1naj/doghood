# Doghood

Mobile-first superapp for dog owners in the CIS. Development is staged; the
repository currently contains **slice 0 (foundation/app shell), slice 2 (auth,
owner profile, city/locale), slice 3 (dog profiles and owner-only permissions),
slice 4 (dog profile photos + opt-in public dog card, private health journal
with attachments, and reminders) and slice 5 (places directory with categories,
attributes, filters and PostGIS nearby search)**. See
`Doghood_Full_TZ_Superapp_2026.docx`
(source of truth) and `Doghood_OpenCode_Master_Prompt_2026.md` (working rules).
Product decisions that are not made yet are listed in
[docs/open-questions.md](docs/open-questions.md).

## Prerequisites

- Java 21 (Temurin recommended), Docker Desktop with Compose v2, Node.js 24, npm.
- Docker must be running for backend integration tests (Testcontainers/PostGIS/MinIO).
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

Local defaults connect the backend to PostgreSQL on `localhost:5432` and the
private MinIO bucket `doghood-private` on `localhost:9000`. Override them with
the `DOG_STORAGE_*` and `SPRING_DATASOURCE_*` environment variables when needed.
`DOG_PLACES_DEMO_FIXTURES` (default `true` locally, set `false` outside local
development) controls the explicitly labelled demo places described below.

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
| POST | `/api/v1/dogs` | yes | Create a dog profile for the current owner |
| GET | `/api/v1/dogs` | yes | List the current owner's dog profiles |
| GET | `/api/v1/dogs/{id}` | yes | Read one dog profile (owner-only) |
| PUT | `/api/v1/dogs/{id}` | yes | Update one dog profile (owner-only) |
| DELETE | `/api/v1/dogs/{id}` | yes | Delete dog + private health objects (owner-only) |
| PATCH | `/api/v1/dogs/{id}/visibility` | yes | Owner enables/disables the public card (`{publicProfile}`) |
| PUT | `/api/v1/dogs/{id}/photo` | yes | Upload/replace profile photo (multipart `file`, owner-only) |
| DELETE | `/api/v1/dogs/{id}/photo` | yes | Remove profile photo (owner-only, idempotent) |
| GET | `/api/v1/public/dogs/{id}` | yes | Public dog card for any signed-in user, only if enabled |
| POST | `/api/v1/dogs/{id}/attachments` | yes | Upload private health attachment (multipart `file`, owner-only) |
| GET | `/api/v1/attachments/{id}/download-url` | yes | Fresh 5-minute signed URL for an owned health attachment |
| GET | `/api/v1/dogs/{id}/health-events` | yes | List health journal entries (owner-only, newest first) |
| POST | `/api/v1/dogs/{id}/health-events` | yes | Add a health journal entry (owner-only) |
| DELETE | `/api/v1/dogs/{id}/health-events/{eventId}` | yes | Delete entry + unlinked private attachment (owner-only) |
| GET | `/api/v1/reminders?dogId=` | yes | List owned reminders (optionally filtered by dog) |
| POST | `/api/v1/reminders` | yes | Create a reminder in the owner's city time zone |
| POST | `/api/v1/reminders/{id}/complete` | yes | Complete an occurrence and schedule the next one |
| DELETE | `/api/v1/reminders/{id}` | yes | Delete an owned reminder |
| GET | `/api/v1/places/categories` | yes | Fixed place-category taxonomy ordered for UI |
| GET | `/api/v1/places/nearby` | yes | PostGIS radius search with category, text, attribute and verification filters |
| GET | `/api/v1/places/{id}` | yes | Place detail with source, verification status, attributes and honest unknown fields |

Example:

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"owner@example.com","password":"Sup3rSecret!"}'
```

Use the returned `token` as `Authorization: Bearer <token>`. In the browser the
token is kept only in React memory — no localStorage, no cookie. A page reload
therefore signs the user out; this is an intentional slice-2 limitation until
the product auth decision is made.

### Dog photo and public card

- A profile photo is optional. The owner uploads it with `PUT /dogs/{id}/photo`;
  JPEG, PNG and WebP up to 10 MB are accepted after server-side signature
  detection (client MIME type and filename are ignored).
- The photo object is stored privately. It is never public in the bucket; access
  uses short-lived signed URLs (5 minutes).
- `publicProfile` is `false` by default. Only the owner can change it via
  `PATCH /dogs/{id}/visibility`.
- Other signed-in users can read `GET /api/v1/public/dogs/{id}` only while the
  flag is enabled. The card exposes `id`, `name`, `breed`, `sex`, `ageMonths` and
  the profile `photo`; it never exposes notes, exact birth date, owner identity,
  health records or attachments.
- A hidden card and a missing dog both return `404 dog_not_found`, so the owner
  cannot be probed through different responses. The owner-only `/dogs/{id}` CRUD
  endpoint still returns `404` for everyone else.
- The frontend public card lives at `/dogs/{id}` and requires an authenticated
  session; the owner profile has a link to it once visibility is enabled.
- Replacing or removing a photo deletes the old object from storage. Deleting a
  dog removes its profile photo and all health attachments from storage.

### Health journal, attachments and reminders

- Health event types: `VACCINATION`, `TREATMENT`, `VISIT`, `PROCEDURE`,
  `WEIGHT`, `NOTE`. `eventDate` is required and cannot be in the future; `notes`
  are capped at 2000 characters. `weightKg` is required only for `WEIGHT`
  (0.1–200 kg, up to 2 decimals) and rejected for other types. The journal is a
  private owner record, not a diagnosis or medical advice.
- Health attachments accept JPEG, PNG, WebP or PDF up to 10 MB, validated by
  file signature. They are owner-only, private in storage, single-use per health
  event, and returned through short-lived signed URLs. Profile photos use a
  separate purpose and cannot be attached to health events.
- Reminders require a completed owner profile with a city time zone. `dueLocal`
  is interpreted in that time zone and stored as `dueAt` + `timeZone`. The time
  must be in the future. Recurrences are `NONE`, `DAILY`, `WEEKLY`, `MONTHLY`,
  `YEARLY`; recurring completions preserve local wall-clock time across DST and
  clamp at month ends (e.g. 31 Jan + 1 month = 28/29 Feb). Completing a finished
  reminder returns `409 reminder_not_active`.
- The home screen shows up to three active reminders from the owner's dogs. The
  slice keeps completion history. Actual email/push delivery and notification
  preferences are deferred to slice 9.

### Places, PostGIS search and demo fixtures

- Categories are a fixed taxonomy (parks, dog areas, cafes, shops, hotels,
  clinics, grooming, trainers, boarding) and make no claim that any real
  business exists. `GET /api/v1/places/categories` returns them sorted.
- `GET /api/v1/places/nearby` requires `lat` and `lon`. Optional query params:
  `radiusMeters` (default `5000`, range `100..50000`), `category` (known slug
  only), `q` (2–100 chars, case-insensitive match on name/address with escaped
  LIKE wildcards, `pg_trgm` indexes), repeated `attribute=KEY:VALUE` (controlled
  vocabulary, all conditions must match — AND semantics), `onlyVerified=true`,
  `limit` (default `20`, max `50`) and `offset` (0–10000). Distances come from
  PostGIS `ST_DWithin`/`ST_Distance` and items are ordered by distance, then name
  and id for stable pagination. Response: `{items,total,limit,offset}` with
  `distanceMeters` on each item.
- Malformed lat/lon/radius/limit/offset/boolean, unknown category or attribute
  key/value, duplicate attribute keys and length-invalid `q` return the unified
  `400 invalid_filter` envelope without echoing the rejected value. Malformed
  place UUID returns `400 invalid_request`; a missing place returns
  `404 place_not_found`.
- Publicly visible statuses are `USER_SUBMITTED`, `BUSINESS_CLAIMED` and
  `MODERATOR_VERIFIED`. `NEEDS_REVIEW` and `REJECTED` are hidden behind the same
  `404 place_not_found` as missing cards. A card is marked verified only with
  `MODERATOR_VERIFIED` plus a real `lastVerifiedAt`; demo rows cannot claim it.
  Unknown description, rules, phone, website, opening hours and attributes are
  returned as `null`/absent and shown in the UI as not specified.
- **Demo fixtures:** five synthetic places (park, dog area, cafe, shop, grooming;
  no clinic) exist only in the demo city (`is_demo=true`, `source=DEMO_FIXTURE`,
  status `USER_SUBMITTED`, no verification date, no ratings/reviews/hours/
  contacts) and are labelled “Демо-место · не проверено”. They are not real
  organizations and are not a pilot-city decision. The seeder is idempotent and
  gated by `DOG_PLACES_DEMO_FIXTURES`; when disabled it does not seed, and any
  existing demo rows are hidden from both search and detail.
- The city API/`City` response now includes nullable `centerLat`/`centerLon`; the
  demo city center (`55.751244, 37.618423`) is used only as an explicit fallback
  search anchor. It is not a pilot-city or map-provider decision.
- Frontend `/map` is a list-based search (no embedded map tiles because the map
  provider is still an open question). Exact browser geolocation is requested
  only after clicking “Искать рядом”, sent only as search coordinates and never
  saved in the profile; if permission is denied or unavailable, the user can
  search from the city center. `/places/{id}` shows category, status, source,
  last-verified date or “не проводилась”, all attributes with their source,
  unknown fields as not specified, and a route action that stays disabled unless
  `NEXT_PUBLIC_ROUTE_URL_TEMPLATE` is configured with `{lat}` and `{lon}`
  placeholders. The route provider is not chosen in code.
- All place endpoints require a bearer token in slice 5. Anonymous public read
  access and per-user/IP rate limiting are not implemented yet; they are recorded
  as open questions. Place suggestions, reviews and the moderation queue belong
  to slice 6.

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
frontend/   Next.js + TypeScript PWA, design system, app shell and app flows
docs/       Architecture decisions and open questions
docker-compose.yml   Local Postgres/PostGIS + MinIO
```

## Current state / limits

- Working: dev infrastructure, health endpoint, unified `{code, message}` error
  envelope, Flyway migrations, PostGIS, Spring Security with hashed opaque
  bearer sessions, owner profile with city/locale onboarding, owner-only dog
  profiles CRUD, optional dog profile photo, opt-in public dog card, private
  health journal with attachments, reminders with recurrence/history, and the
  places directory with PostGIS nearby search, filters, detail cards and gated
  demo fixtures.
- Frontend flows: mobile-first auth/onboarding, dog CRUD, dog profile tabs for
  photo/visibility, health journal, reminders, home nearest reminders, places
  search on `/map` and place detail on `/places/{id}`. All pages cover loading,
  empty, error, success and disabled states.
- Household access is not implemented: dog profiles, health records and
  reminders are visible only to their owner. Another owner receives the same
  `404 dog_not_found` as for a missing dog, which prevents IDOR and pet-id
  enumeration.
- Not implemented yet: antivirus/scanning or moderation for uploaded photos and
  documents, EXIF stripping, account deletion/export, notification delivery and
  preferences, household sharing, place suggestions/moderation queue, place
  reviews, lost pets, social flow, billing.
- No real places, clinics, reviews, ratings, opening hours or real-user activity
  are seeded. The only city is explicitly `demo=true` and labelled as such in the
  UI. The five demo places are explicitly `demo=true`, labelled as demo and
  unverified, and are disabled/hidden when `DOG_PLACES_DEMO_FIXTURES=false`.
- Slice-2 technical assumptions (not final product decisions): email/password
  with BCrypt, opaque 12-hour session stored as SHA-256 hash, only `ru` locale.
  Slice-4 storage uses an S3-compatible API locally via the legacy MinIO image
  (chosen because official MinIO images were not publicly pullable here); the
  production S3 provider remains open. See
  [docs/open-questions.md](docs/open-questions.md) for all open product
  decisions, including photo/document policy, retention, notification channels,
  place visibility/moderation and anonymous place access, and pilot city/map
  provider.
