# Launch readiness — Novosibirsk pilot

Status: started after P2 branch closure (2026-12-26). This is the working plan
for the main task: make the modular monolith ready for a closed pilot in
**Новосибирск** without fabricating places, reviews, activity or ratings.
Application visual design remains a following phase.

## 1. Pilot city (P3-1, implemented)
- `V31__launch_city.sql` adds `cities.is_launch_city` with a partial unique index
  and marks the directory's Новосибирск row as the single launch city.
- `GET /api/v1/cities` and city payloads expose `isLaunchCity`; the featured-city
  order and existing city IDs stay unchanged to avoid breaking clients/tests.
- `CityPicker`/`PublicCityChooser` show the «Пилотный город» badge next to
  Новосибирск and explain that other featured cities remain test cities.
- Still open for the pilot shell: any dedicated launch-city flag usage in
  discovery/feed defaults, public-city preselection policy, and a real curated
  place base (see below).

## 2. Real starter places (import tooling implemented in P3-2; dataset/terms open)
- No invented places/reviews/ratings/hours. Demo fixtures stay off by default
  (`DOG_PLACES_DEMO_FIXTURES=false`).
- **Implemented (P3-2):** ADMIN-only import workflow for real Novosibirsk place
  candidates: `V32__place_import.sql` adds nullable `source_name`/
  `source_reference` on `places` and `place_suggestions` plus
  `place_suggestions.imported_at`; `POST /api/v1/admin/places/import` accepts
  `{sourceName, sourceReference, places:[...1..100 rows...]}` (same fields and
  validation as place suggestions), rejects malformed batches atomically, skips
  exact duplicates (same launch city + category + trimmed case-insensitive
  name/address) and creates **PENDING suggestions + hidden `NEEDS_REVIEW`
  place rows** (`source=MODERATOR_IMPORT`, no `lastVerifiedAt`) in Новосибирск
  attributed to the importing ADMIN. Nothing is public until a moderator
  approves it in the existing queue (`/api/v1/moderation/queue?type=PLACE_SUGGESTION`
  or `/admin` «Публикации»); approval publishes the card as
  `MODERATOR_VERIFIED` with `lastVerifiedAt` and carries `sourceName`/
  `sourceReference` to the public place detail; rejection keeps it hidden.
  `/admin` has the ADMIN-only «Импорт мест» tab (real-data policy, JSON format
  help, client validation, error/retry, created/skipped summary, suggestion
  ids), and `/moderation` shows source attribution on imported suggestion
  cards. Audit remains the existing `PLACE_APPROVED`/`PLACE_REJECTED` actions.
- **Still open (content + operations, not code):** before any actual import,
  confirm OSM/ODbL and any provider/partner terms, decide which datasets are
  permitted, check Novosibirsk coverage and record attribution; curate and
  manually spot-check the real starter dataset before loading it; no fabricated
  clinics, parks or services. The importer accepts already prepared JSON rows
  and does not fetch OSM itself; it has no city/district selector (always the
  single launch city) and no batch-history/undo endpoint. Approved cards are
  marked verified at approval time by a moderator who should verify against the
  recorded source; future source-evidence/`lastVerifiedAt` policy (e.g. OSM
  rows kept unverified until field-checked) remains a product/content decision.
- Place photos/contact details require the same moderation and source evidence.

## 3. Production integrations & operations (audit and harden)
- SMTP provider/sender domain/DNS, bounce handling; Mailpit is local only.
- VAPID key/contact rotation and real browser push delivery checks.
- Telegram bot production token, HTTPS webhook hosting, Bot API monitoring;
  SMS fallback policy for users without Telegram still open.
- S3-compatible production bucket, private ACL, lifecycle/backup and restore
  drill; orphan-object reconciliation after failed post-commit deletions.
- Secret management and env validation for all `DOG_*`/`SPRING_*` values;
  no secrets in logs or repo; `.env` remains ignored.
- Database migrations/backup/restore and point-in-time recovery checks.
- Real ClamAV operations, signature update monitoring and quarantine retention
  policy; moderation staffing and SLA escalation notifications.
- Rate-limit thresholds/WAF/edge policy, public-read caching and monitoring.

## 4. Security, privacy and release checks
- Re-run backend `./mvnw -B verify`, frontend lint/typecheck/build and full
  Playwright (mobile + desktop) after each readiness slice.
- Live checks against real backend + PostgreSQL + MinIO + Mailpit + ClamAV with
  synthetic cleanup and clean-log assertions.
- Review account deletion/export legal retention policy, admin `ADMIN`
  assignment process, dependency/licence audit and penetration/IDOR checklist.
- Closed pilot metrics: activation (dog profile + useful action), map coverage
  quality, D7/D30 retention, moderation SLA and report rate.
