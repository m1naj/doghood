# Launch readiness — Novosibirsk pilot

Status: P3-1 pilot city, P3-2 place-import tooling, P3-3 production
configuration guard, P3-4 local/staging backup-restore drill tools and P3-5
security headers + release audit implemented (2026-12-26). This is the working plan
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

## 3. Production integrations & operations (P3-3 config guard implemented; live ops open)
- **Implemented (P3-3):** `SPRING_PROFILES_ACTIVE=prod` enables
  `ProductionReadinessGuard` (fails startup with failed check ids only, never
  secret values) and disables Springdoc/Swagger by default; the same report is
  available to ADMIN at `GET /api/v1/admin/launch-readiness` and `/admin`
  «Готовность» tab. It validates 15 areas: launch city, non-default DB
  password, HTTPS private S3 endpoint/keys/bucket, demo fixtures off,
  ClamAV+quarantine on, rate-limit enabled/strong pepper, phone pepper/test
  mode off, real SMTP host/auth/STARTTLS/credentials, real sender domain,
  HTTPS frontend/verification/family URLs, HTTPS-only CORS without `*`,
  API docs disabled, geocoder HTTPS/real User-Agent, Telegram credentials
  (disabled = WARN, partial/placeholder = FAIL), Web Push VAPID pair/contact
  (disabled = WARN). `DOG_CORS_ALLOWED_ORIGINS` now configures CORS.
  `.env.production.example` documents required variables with placeholders
  only; copied placeholders fail the guard. Full backend verify passed **130
  tests**, full Playwright **182**, frontend build/typecheck/lint clean; a live
  jar + PostgreSQL check (`52 assertions`) verified fail-fast startup on local
  defaults, successful `prod` startup with complete synthetic config,
  `ready=true` (13 PASS, 2 WARN), disabled API docs returning unified
  `404 not_found`, configured CORS and no secrets in report/logs, with clean
  synthetic cleanup. `LaunchReadinessServiceTest`,
  `LaunchReadinessIntegrationTest` and Playwright
  `tests/launch-readiness.spec.ts` cover the slice; README/docs document it.
- **Implemented (P3-4):** `scripts/ops/db-backup.mjs` +
  `db-restore-drill.mjs` (PostgreSQL custom dump + SHA-256/manifest, restore
  into a temporary `doghood_restore_drill_*` DB, verify schema/extensions/
  Flyway/anchor counts/PostGIS, always drop temp DB; tampered backups rejected)
  and `storage-backup.mjs` + `storage-restore-drill.mjs` (local compose MinIO
  bucket tar + content fingerprint, safe-path validation, temp-dir extraction,
  cleanup; local drill only). `backups/` is gitignored; runbook and production
  backup requirements are in `docs/operations.md`. Live drill passed **35
  assertions** against real PostgreSQL + MinIO with clean synthetic cleanup.
- **Still open (ops/live, not code):** managed production PostgreSQL
  encrypted backups/PITR/WAL archiving, offsite copy, RPO/RTO/retention and
  isolated restore smoke-test; real SMTP provider/sender domain/DNS
  (SPF/DKIM/DMARC) and bounce handling; Mailpit remains local only; VAPID
  key/contact rotation and real browser push delivery checks; Telegram bot
  production token + HTTPS webhook registration/monitoring and SMS-fallback
  policy; production S3 bucket/private ACL/versioning/replication/lifecycle and
  orphan-object reconciliation after failed post-commit deletions (local MinIO
  tar is not a production backup); monitoring/secret-manager integration;
  ClamAV signature update/retention operations; moderation staffing and SLA
  escalation notifications; edge/WAF/CDN caching and rate-limit tuning; live
  checks with real providers. The guard validates configuration shape only, not
  provider reachability or DNS/legal approvals.

## 4. Security, privacy and release checks
- **Implemented (P3-5):** baseline security headers on backend API responses
  (nosniff, frame deny, no-referrer, permissions policy, HSTS on secure
  requests) and frontend Next.js responses (nosniff, frame deny,
  strict-origin-when-cross-origin, permissions policy, COOP same-origin);
  engineering self-audit and open external items are recorded in
  `docs/security-release-audit.md`. `SecurityHeadersIntegrationTest` and
  Playwright `tests/security-headers.spec.ts` cover the headers; `npm audit`
  reported 0 vulnerabilities across 406 dependencies on 2026-12-26.
- **Still open:** TLS/HSTS at the edge and trusted forwarded headers, CSP
  (nonce/hash for Next.js + OSM tiles + service worker), backend Maven
  SCA/SBOM and licence review, admin 2FA/dual-control process (ADMIN still SQL),
  legal/privacy/retention/OSM-attribution review, independent penetration
  test/IDOR retest and a restore drill in the real production topology.
- Re-run backend `./mvnw -B verify`, frontend lint/typecheck/build and full
  Playwright (mobile + desktop) after each readiness slice.
- Live checks against real backend + PostgreSQL + MinIO + Mailpit + ClamAV with
  synthetic cleanup and clean-log assertions (P3-3 and P3-4 completed; see
  README sections).
- Closed pilot metrics: activation (dog profile + useful action), map coverage
  quality, D7/D30 retention, moderation SLA and report rate.
