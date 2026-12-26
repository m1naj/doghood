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

## 2. Real starter places (next, content + tooling)
- No invented places/reviews/ratings/hours. Demo fixtures stay off by default
  (`DOG_PLACES_DEMO_FIXTURES=false`).
- Build an ADMIN-only import/review workflow for a real Novosibirsk starter
  dataset with explicit `source`, source URL/attribution, `verificationStatus`
  and `lastVerifiedAt`; imported OSM/partner rows start honestly as unverified
  (`USER_SUBMITTED`) until manually checked, then become `MODERATOR_VERIFIED`.
- Before any import: confirm OSM/ODbL and any provider terms, check Novosibirsk
  coverage, and record attribution. No fabricated clinics, parks or services.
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
