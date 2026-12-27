# Doghood — техническая документация и инструкции разработчика

> Продуктовое описание приложения — в [`README.md`](../README.md).
> Этот документ содержит команды запуска, архитектурные детали и справочник API.

Mobile-first superapp for dog owners in the CIS. Development is staged; the
repository currently contains **slice 0 (foundation/app shell), slice 2 (auth,
owner profile, city/locale), slice 3 (dog profiles and owner-only permissions),
slice 4 (dog profile photos + opt-in public dog card, private health journal
with attachments, and reminders), slice 5 (places directory with categories,
attributes, filters and PostGIS nearby search), slice 6 (Russian city
directory with profile search and city change, place suggestions, reviews and
the moderation queue) and slice 7 (lost/found pet reports with approximate
zones, expiry, status and moderation), slice 8 (city-local community feed:
text posts with pre-moderation, own-post statuses and deletion), and all five
P0 slices: **P0-1 (email confirmation with a transactional email outbox and
Mailpit locally)**, **P0-2 (moderation SLA/rejection reasons/appeals, user
reports, account blocks and the admin panel with an audit journal)**,
**P0-3 (ClamAV scanning before storage, EXIF/GPS metadata stripping and a
private quarantine for infected uploads)**, **P0-4 (irreversible account
deletion with an anonymized tombstone and a JSON data export with temporary
attachment links)**, **P0-5 (database-backed rate limiting/anti-spam and
public read access to published/opt-in content)**, **P1-1 maps (interactive
Leaflet/OpenStreetMap view with attribution, configurable tile URL and a cached,
throttled Nominatim-compatible address geocoder proxy)** and **P1-2 family
access (email invitations, owner/FAMILY_ADMIN/MEMBER roles and server-side
shared-dog permissions for profile, photo, health journal, attachments and
reminders)**, plus the pilot launch foundation: **P3-1** (Novosibirsk launch
city) and **P3-2** (ADMIN-only import of real place candidates through the
existing moderation queue, with source attribution and duplicate skipping; no
fabricated data) and **P3-3** (production configuration guard with fail-fast
`prod` profile validation and an ADMIN-only launch-readiness report covering
secrets, storage, email, URLs, CORS, docs, geocoder, Telegram and Web Push)
and **P3-4** (PostgreSQL/MinIO backup and restore-drill scripts with checksum
manifests, temporary restore verification and cleanup) and **P3-5** (baseline
API/frontend security headers plus a security/release audit with open external
items) and the first full mobile-first design refresh **D1** (light/dark theme
system, settings hub with the gear in the profile, password change and
notifications entry, floating glass bottom dock, seamless feed and new visual
language across every page; see `docs/design-system.md`). See
`Doghood_Full_TZ_Superapp_2026.docx`
(source of truth) and `Doghood_OpenCode_Master_Prompt_2026.md` (working rules).
Product decisions that are not made yet are listed in
[docs/open-questions.md](docs/open-questions.md).

## Sale-readiness work (2026-12-27)

See `docs/ROADMAP.md`, `docs/IMPLEMENTATION_LOG.md`, `docs/SALE_READINESS.md`,
`docs/PRODUCT_AUDIT.md` and `docs/KNOWN_LIMITATIONS.md` for the full register
and status. Completed in this stage:

- **P0-01 lost/found completion** — migration `V33` adds required `eventAt`
  (not in the future) and `contact` (2–160 chars) to new reports; the public
  contact is exposed only while the report is active and hidden after
  close/expiry (still visible to the author and moderators); `q` searches
  active city reports by pet name, description or approximate area (2–80
  chars, escaped `%`/`_`/`\`, combines with `type`); form, feed search,
  moderation and account export updated.
- **P0-02 public rules** — `/rules` (version 27.12.2026) plus links from
  reports, post/lost-pet/place forms and settings.
- **P0-04 password recovery** — migration `V34`
  (`password_reset_tokens`, SHA-256 only, single-use TTL 30 min by default),
  `POST /api/v1/auth/forgot-password` (generic `202`, no email enumeration,
  IP+email limits) and `POST /api/v1/auth/reset-password` (revokes all
  sessions, rejects reusing the current password, `204`); pages
  `/forgot-password` and `/reset-password`; settings
  `DOG_AUTH_PASSWORD_RESET_TTL` / `DOG_AUTH_PASSWORD_RESET_URL_BASE`.
- **P0-03 pilot place candidates** — `docs/pilot/` contains 60 OSM/ODbL
  candidates for Novosibirsk (22 dog areas, 8 parks, 10 clinics, 11 pet
  shops, 9 groomers) as an import request for the existing ADMIN import
  endpoint plus a review CSV; not published, manual moderation and ODbL
  review required. Dog-friendly cafes/hotels were not invented (no OSM tags).
- **P0-05 production packaging** — `backend/Dockerfile`,
  `frontend/Dockerfile` (Next standalone), `.dockerignore`,
  `docker-compose.prod.example.yml`, `deploy/Caddyfile`,
  `scripts/ops/smoke.mjs`; env examples include `APP_DOMAIN` and
  `NEXT_PUBLIC_*`. Images build locally; real staging/providers remain P0-06.
- **P0-08 SBOM/licences** — CycloneDX SBOM on `verify` (CI artifact),
  `npm audit --audit-level=high` in CI, `docs/licenses.md`,
  `THIRD_PARTY_NOTICES.md`, `docs/ownership-and-assets.md`.
- **P1-01 care calendar and shared care** — migration `V35` adds reminder
  `category` (`CARE`/`VACCINATION`/`TREATMENT`/`MEDICATION`/`GROOMING`/`WALK`/
  `FEEDING`/`OTHER`), `details` and optional household `assignee_user_id`
  (owner or household member only, server-checked); `/care` aggregates
  reminders across all accessible dogs, filters by category and completes
  tasks; `/dog/{id}/reminders` creates/assigns them.
- **P1-02 structured vet visits and vaccinations** — migration `V36` adds
  `VISIT` fields (clinic, vet, reason, recommendations, cost) and
  `VACCINATION` fields (vaccine name, next due date) with type/date/cost
  checks; `/dog/{id}/health` shows dynamic fields and a vaccination calendar;
  JSON export includes the fields.
- **Legal desk review** — `docs/legal/COMPLIANCE_REVIEW_REPORT.md` checks the
  current drafts/code against 152-ФЗ, 149-ФЗ and IP/licence risks. It is an
  engineering/legal desk review, **not a legal opinion**; operator details,
  RKN notices, separate consents, public-data consent, localisation/cross-border
  and retention remain blockers before public launch. Provider list for P0-06:
  `docs/PRODUCTION_PROVIDERS.md`.
- **P1-06 lost-pet map layer** — `/map` checkbox loads active city reports
  with approximate coordinates and shows LOST/FOUND markers with popups to
  `/lost-pets` (reports without coordinates are not mapped); loading/error/
  retry/count states.
- **P1-08 offline fallback** — `/offline` page cached by service worker
  `doghood-shell-v3`; failed navigations return it instead of stale data.
- **Docs** — legal drafts (`docs/legal/`, DRAFT for a lawyer), commercial
  drafts (`docs/sale/`), pilot dataset (`docs/pilot/`), QA/device/
  accessibility/monitoring checklist (`docs/qa-accessibility-monitoring.md`),
  licences/ownership and handover documents. Production providers, legal
  approval, real pilot and remaining P1 items are still open and are not
  claimed as done.

## Product decisions and priorities (recorded 2026-12-22)

The product owner answered questions #1–#18; the full decision log and
implementation gaps are in [docs/open-questions.md](docs/open-questions.md).
Key decisions:

- **Launch:** start with **Новосибирск**; Москва, Санкт-Петербург and Красноярск
  stay test cities; open all of Russia later. Since P3-1 the city directory
  marks the single launch city (`cities.is_launch_city`, Novosibirsk) and the
  city picker shows the «Пилотный город» badge; since P3-2 ADMIN can import
  real place candidates with source name/reference into Новосибирск as pending,
  hidden suggestions that moderators review manually. Since P3-3 production
  runs with `SPRING_PROFILES_ACTIVE=prod`: the backend fails fast on unsafe/local
  configuration (demo fixtures, disabled antivirus, default secrets, localhost
  mail/URLs/CORS, enabled API docs, placeholder geocoder contact), and ADMIN can
  view the same checks at «Готовность» in `/admin`; optional Telegram/Web Push
  are warnings when disabled. Since P3-4 `scripts/ops/` has reproducible
  PostgreSQL and local MinIO backup/restore-drill tools with checksum manifests
  and temporary restore verification; production managed PITR/S3 backups remain
  deployment work (`docs/operations.md`). Since P3-5 both API and frontend send
  baseline security headers (nosniff, frame deny, referrer/permissions policy;
  HSTS on secure API requests), and `docs/security-release-audit.md` records
  the engineering self-audit plus remaining external items (TLS/CSP, backend
  SCA, providers, legal/pen test). See `.env.production.example` and
  `docs/launch-readiness.md`.
- **Maps:** OpenStreetMap + a compatible geocoder (check coverage, cost, licence
  and attribution before launch).
- **Community:** keep the city feed of publications; walks/meetups are not added
  for now. Text comments on published community posts are implemented (P2-4:
  pre-moderation with the trusted-author bypass, rejections/appeals, reports,
  blocking and post-author notifications), and reactions «Поддержать»/«Лапа»
  on published posts and comments are implemented (P2-5: set/switch/remove per
  user, block-aware aggregated counts, rate limit, no pre-moderation or
  notifications), comments on published non-demo place cards are
  implemented (P2-6: newest-first list, pre-moderation with trusted bypass,
  rejections/appeals, reports, blocking, own statuses/deletion; comments do not
  affect place ratings), and **post photos are implemented (P2-8)**: up to four
  JPEG/PNG/WebP images per post, scanned fail-closed, EXIF/GPS/comments stripped,
  stored privately and shown with short-lived signed URLs; photos can be added
  while a post awaits moderation or by a currently trusted author of an
  auto-published post, and the author can delete them in any status. **Author
  profiles and follows are implemented (P2-9)** in an Instagram-like style:
  public profile with avatar, display name, unique `@username`, bio, trusted
  badge, counts and a published-posts grid; follow/unfollow; community posts
  and comments link to author profiles (moderation queues stay anonymous).
  The personal community feed (`feed=for-you`) is composed from followed
  authors' posts first and city recommendations second, with `feedSource`
  preparing a future `PROMOTED` advertising source (no ads/fake items yet).
  **Photos on community comments are implemented (P2-10)**: up to two
  JPEG/PNG/WebP images per comment through the same fail-closed AV/EXIF/private
  storage pipeline, sharing the comment's moderation decision, with author
  deletion and quarantine/export/erasure cleanup.
  **Public author links outside the community are implemented (P2-11)**:
  published place reviews and place comments, publicly readable lost-pet
  reports and opt-in public dog cards include the same public
  `author {username, displayName, avatarUrl, avatarUrlExpiresAt,
  trustedPublisher}` summary linking to `/u/{username}`; moderation/admin queues
  stay anonymous and hidden/disabled/deleted authors fall back to a neutral
  label. **Follower/following list screens are implemented (P2-12)**: public
  paginated `/u/{username}/followers` and `/following` pages backed by profile
  list endpoints with visible-only accounts, viewer `following`/`self` flags
  and inline follow/unfollow controls. **Moderated place photos are implemented
  (P2-13)**: authenticated users add JPEG/PNG/WebP photos (≤10 МБ, fail-closed
  AV, EXIF/GPS stripping, private storage) to published non-demo place cards;
  all photos are pre-moderated, shown publicly only after approval, support
  rejection/appeal and author deletion, and clean up on place/account erasure.
  User-level blocking across community
  posts, lost pets, place reviews and public dog cards (P2-1/P2-2), reports
  (P0-2) and notifications (P1-3) are implemented; separate groups/DMs are not
  needed now. Remaining P2 growth: follow notifications and more cities;
  optional threading/editing/reactions on other content and ads are not
  product-approved.
- **Moderation:** new publications pass pre-moderation within up to 24 hours;
  rejection includes a reason and can be appealed. Since P2-3, users with the
  trusted-publisher flag (`Доверенный автор`) bypass pre-moderation for community
  posts, lost-pet reports, place reviews and place suggestions; the flag is
  granted manually by an ADMIN or automatically after confirming both email and
  phone. Since P2-4 comments on community posts follow the same rule: regular
  users' comments are pre-moderated, trusted authors' comments publish
  immediately. Reactions on posts and comments (P2-5) are lightweight and are
  not pre-moderated; they are available only on published content. Place
  comments (P2-6) follow the same pre-moderation/trusted-bypass rule as
  community comments and apply only to published non-demo places. Post photos
  (P2-8) share the post's moderation decision (the queue previews them, approval
  publishes them together with the post) and cannot be appended by a regular
  author after moderation. Comment photos (P2-10) follow the same rule for
  comments: the queue previews them, approval publishes them together with the
  comment, and regular authors can append them only while the comment is
  pending (trusted authors while still trusted on an auto-published comment).
  Public author links (P2-11) do not change moderation: the shared queue and
  admin views still expose no public profile summary for reviews, place
  comments, lost pets or dog cards.
- **Registration:** email + password with email confirmation (phone/social
  login later); Russian at launch. Optional phone verification for trusted
  status (P2-3) now uses a free **Telegram bot** contact-sharing flow (P2-7);
  the legacy email-code test mode is disabled by default; an SMS fallback for
  users without Telegram remains open for later.
- **Demo data:** no fabricated places in production — only real objects.
- **Account:** users can delete their account and download their data; personal
  data is deleted within 30 days except what law requires to keep.
- **Files:** photos up to 10 MB, format checks, antivirus, EXIF location
  stripping; medical documents stay private.
- **Notifications:** Push + email, configurable for reminders, lost pets,
  moderation and community activity.
- **Public cards and access:** public dog cards only by owner consent, with
  search, reports and anti-scraping protection; public read of allowed content,
  publishing only after login, rate limiting and anti-spam.
- **Admin:** separate admin panel for users, moderators, reports, publications,
  blocks and audit log.
- **Lost pets:** 30-day publication + 30-day extension, photos for found dogs,
  nearby notifications, reports and closing after found.
- **Storage:** S3-compatible cloud storage with private files and backups.

**Priorities:** **P0 before launch** — email confirmation; moderation/admin
panel; file security (antivirus/EXIF); account deletion/export; rate
limiting/anti-spam. **P1 full MVP** — maps; family access; push/email
notifications; improved lost-pet reports; public card discovery. **P2 growth** —
community comments/reactions/photos/author profiles (user-level blocking across
the community feed, lost pets, place reviews and public dog cards is implemented
as P2-1/P2-2, trusted publishers with instant publication as P2-3, comments on
community posts with moderation/trusted bypass as P2-4, reactions on posts
and comments as P2-5, comments on published non-demo place cards as P2-6, free
Telegram-bot phone verification as P2-7, photos in community posts as P2-8,
author profiles/follows/personal feed as P2-9, photos in community comments
as P2-10, public author links outside community as P2-11 and
follower/following list screens as P2-12 and moderated photos of place cards
as P2-13); more cities.

The repository currently implements the technical baseline through slice 8,
**all five P0 slices** (P0-1 email confirmation, P0-2 moderation/admin panel,
P0-3 file security, P0-4 account deletion/data export, P0-5 rate
limiting/anti-spam with public read access), **P1-1 maps** (OpenStreetMap
tiles + geocoder proxy/UI), **P1-2 family access** (invitations, roles and
shared pet permissions), **P1-3 notifications** (per-topic email/Web Push
preferences, VAPID push subscriptions/outbox and reminder/moderation/lost-pet/
community notifications), **P1-4 improved lost-pet reports** (one-time
+30-day extension, photos for found/no-profile dogs through AV/EXIF stripping and
quarantine, complaints, closing after found and city-local notifications) and
**P1-5 public dog card discovery, reports and anti-scraping** (city-scoped
opt-in directory with name/breed and sex search, `PUBLIC_DOG_CARD` complaints in
the shared admin queue, immediate opt-out/block hiding and dedicated search/card
rate limits), **P2-1 user-level blocking** (block a published content author
with mutual hiding in the city feed and community notifications, `/blocks`
list/unblock, export/erasure) and **P2-2 cross-section blocking** (blocking also
targets lost-pet reports, place reviews and public dog cards; hides them
mutually in feeds, detail links, review lists/ratings, directory search and
lost-pet notifications), **P2-3 trusted publishers** (`Доверенный автор` flag
via admin grant or email+phone verification, instant publication of posts, lost
pets, reviews and places without moderation) and **P2-4 community comments**
(comments on published posts with pre-moderation, trusted-author instant
publication, rejections/appeals, reports, blocking and post-author
notifications), **P2-5 community reactions** (`SUPPORT`/`PAW` reactions on
published posts and comments with atomic set/switch/remove, block-aware counts,
rate limiting and export/erasure cleanup) and **P2-6 place comments** (newest-
first comments on published non-demo places with pre-moderation/trusted bypass,
rejections/appeals, reports/blocking, own lists/deletion and export/erasure) and
**P2-7 Telegram-bot phone verification** (free one-time deep-link + Telegram
contact-sharing flow replacing the legacy email-code test mode, which is now
disabled by default; verified E.164 phone still auto-grants trust after
email+phone verification) and **P2-8 community post photos** (`V27`, up to four
AV-scanned, EXIF/GPS-stripped private JPEG/PNG/WebP photos per post, signed URLs
in feeds/own lists/moderation previews, author deletion and quarantine/export/
erasure cleanup) and **P2-9 author profiles, follows and personal feed**
(`V28`, unique usernames/display names/bios/private AV-scanned avatars,
follow/unfollow, public profile + published post grid, block-aware visibility,
`feed=for-you` with `FOLLOWING`/`CITY_RECOMMENDED` sources and reserved
`PROMOTED` slot, author summaries on community posts/comments, export/erasure
cleanup) and **P2-10 community comment photos** (`V29`, up to two private
AV-scanned, EXIF/GPS-stripped JPEG/PNG/WebP photos per comment, signed URLs in
comments/own list/moderation previews, pending-or-trusted-while-trusted appends,
author deletion and quarantine/export/erasure cleanup) and **P2-11 public author
links outside community** (public `author` summaries on published place
reviews/comments, lost-pet reports and opt-in public dog cards, linking to
`/u/{username}`, with neutral fallback for hidden/missing profiles and anonymous
moderation queues), **P2-12 follower/following lists** (public paginated
`/api/v1/profiles/{username}/followers|following` and `/u/{username}/followers|following`
screens, visible-account filtering, viewer `following`/`self` flags and inline
follow/unfollow) and **P2-13 moderated place photos** (`V30__place_photos.sql`,
up to 6 active photos per published non-demo place, all pre-moderated, signed
URLs, rejection/appeal/overturn, quarantine target `place_id`,
export/erasure/cascade cleanup) and the pilot launch foundation **P3-1**
(`cities.is_launch_city`, Novosibirsk as the single launch city with
`isLaunchCity` in the city API and «Пилотный город» in the picker;
`docs/launch-readiness.md` records real-data and production-readiness work)
and **P3-2** (`V32__place_import.sql`, ADMIN-only
`POST /api/v1/admin/places/import` and `/admin` «Импорт мест» tab: real place
candidates become PENDING suggestions + hidden NEEDS_REVIEW cards in the pilot
city, attributed to the importing ADMIN, with `sourceName`/`sourceReference`
kept on suggestions/places and shown in the moderation queue and public place
detail; exact duplicates are skipped; approval/rejection stays in the existing
queue). All
five P0 slices, all five P1 slices and the first thirteen P2 slices are
implemented, together with P3-1 and P3-2. Production email
provider/sender domain/DNS configuration, production Telegram bot
token/webhook HTTPS hosting and operational Telegram Bot API monitoring, a real
SMS fallback for users without Telegram (P2-7 now covers phone verification
through the free Telegram bot; the legacy email test mode is off by default),
production VAPID key/contact setup and operational
assignment of `ADMIN` accounts, automatic SLA escalation notifications (author
moderation/appeal notifications exist in P1-3; escalation is still open),
production antivirus operations/signature monitoring, media moderation workflow,
quarantine retention policy, the final legal retention/grace-period policy for
deleted accounts, production edge/WAF or CAPTCHA anti-bot controls, rate limit
tuning, production OSM tile/Nominatim provider choice (self-hosted/commercial)
and pre-launch map coverage checks remain open items.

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
Mailpit (local email inbox): `http://localhost:8025`

Local defaults connect the backend to PostgreSQL on `localhost:5432`, the
private MinIO bucket `doghood-private` on `localhost:9000`, SMTP on
`localhost:1025` (Mailpit) and ClamAV on `localhost:3310` (started by
`docker compose up -d`). Verification emails are visible in the Mailpit UI at
`http://localhost:8025`. The ClamAV container needs some time on first start
while it loads signatures; uploads fail closed (`503 file_scan_unavailable`)
until the daemon is healthy. Override these with the `DOG_STORAGE_*`,
`SPRING_DATASOURCE_*`, `SPRING_MAIL_*` and `DOG_FILES_ANTIVIRUS_*` environment
variables when needed; production must configure a real SMTP provider, sender
domain and DNS (`SPRING_MAIL_*`, `DOG_MAIL_FROM`, `DOG_MAIL_FROM_NAME`) and a
production antivirus endpoint (`DOG_FILES_ANTIVIRUS_MODE=clamav`,
`DOG_FILES_ANTIVIRUS_CLAMAV_HOST/PORT`).
`DOG_FILES_ANTIVIRUS_QUARANTINE_ENABLED=true` keeps infected uploads isolated in
a private quarantine prefix for ADMIN metadata review/purge; `disabled` scanner
mode exists only for tests/diagnostics and must never be used in production.
`DOG_CORS_ALLOWED_ORIGINS` overrides the backend CORS origin list (defaults to
`http://localhost:3000,http://127.0.0.1:3000`). For production set
`SPRING_PROFILES_ACTIVE=prod` (see `.env.production.example`): the `prod`
profile disables Springdoc/Swagger unless explicitly overridden and runs a
fail-fast launch-readiness guard before the app becomes ready; it refuses to
start on local/default secrets, demo fixtures, disabled antivirus/quarantine,
localhost or placeholder SMTP/URLs/CORS, enabled API docs, a placeholder
geocoder User-Agent, or partial Telegram/Web Push configuration. The same
checks (without secret values) are available to ADMIN via
`GET /api/v1/admin/launch-readiness` and the «Готовность» tab in `/admin`;
disabled Telegram/Web Push are warnings, not failures.
`DOG_PLACES_DEMO_FIXTURES` controls the explicitly labelled synthetic demo
places described below. The backend default is now `false` (production-safe:
no fabricated places); for local demo data set
`DOG_PLACES_DEMO_FIXTURES=true` when starting the backend (on Windows:
`$env:DOG_PLACES_DEMO_FIXTURES="true"; ./mvnw spring-boot:run`). The local
`.env.example` uses `true` for Compose; keep it `false` in production.
`DOG_MODERATION_SLA_HOURS` (default `24`, range 1..168) sets the SLA for pending
publications; `DOG_MODERATION_APPEAL_WINDOW_DAYS` (default `14`, range 1..90) is
the window for an author to appeal a rejection. `ADMIN` accounts are assigned
operationally via SQL (for example
`UPDATE app_users SET role='ADMIN' WHERE email='...';`); no API can grant or
remove `ADMIN`.
`DOG_LOST_PETS_EXPIRY_DAYS` (default `30`, range 1..365) is the technical
default for how many days an approved lost-pet report stays active.
`DOG_ACCOUNT_EXPORT_FILE_LINK_TTL` (default `PT1H`, allowed range 5 minutes to
24 hours) sets the lifetime of temporary attachment links inside the JSON data
export; the export itself contains no storage keys and never exposes quarantined
files. Rate limiting and anti-spam (P0-5) are enabled by default
(`DOG_RATE_LIMIT_ENABLED=true`): fixed windows are stored in PostgreSQL
(`rate_limit_buckets`, migration `V15`) so they are shared by instances, and
IP/email/user identifiers are stored only as HMAC-SHA256 hashes keyed by
`DOG_RATE_LIMIT_PEPPER` — set a unique secret in production. Each rule can be
tuned with `DOG_RATE_LIMIT_<RULE>_LIMIT` / `_WINDOW`; see `.env.example` and the
P0-5 default table below. Anonymous reads of public endpoints are limited per
socket peer IP (configure trusted forwarded headers at the server/container
level behind a reverse proxy, never client-supplied `X-Forwarded-For`);
authenticated public reads are limited per user.
Public dog card discovery (P1-5) adds dedicated anti-scraping rules
`DOG_RATE_LIMIT_PUBLIC_DOG_SEARCH_LIMIT/_WINDOW` (default 30/min for
`GET /api/v1/public/dogs`) and `DOG_RATE_LIMIT_PUBLIC_DOG_CARD_LIMIT/_WINDOW`
(default 60/min for `GET /api/v1/public/dogs/{id}`), both stacked on
`public-read` and scoped per anonymous socket IP or authenticated user.
Trusted publishers and phone verification (P2-3, P2-7): `/profile` confirms a
phone through the free Telegram bot (one-time deep link, Telegram `request_contact`
share; details in the P2-7 section) and still auto-grants «Доверенный автор»
after verified email + phone. The legacy email-code test mode
(`/api/v1/me/phone/request|verify`) is disabled by default
(`DOG_PHONE_TEST_EMAIL_ENABLED=false`, returns `503 phone_test_mode_disabled`)
and is only for local diagnostics/tests; `DOG_PHONE_CODE_TTL` and
`DOG_PHONE_CODE_PEPPER` configure that test mode. Telegram bot settings:
`DOG_TELEGRAM_BOT_TOKEN`, `DOG_TELEGRAM_BOT_USERNAME`,
`DOG_TELEGRAM_WEBHOOK_SECRET`, `DOG_TELEGRAM_API_BASE_URL`,
`DOG_TELEGRAM_LINK_TTL` (default `PT10M`), `DOG_TELEGRAM_SEND_TIMEOUT`
(default `PT5S`); `phone-code-user` and `phone-code-phone` limit link starts and
contact verification attempts to 5/hour each. An SMS fallback for users without
Telegram is still open.
Maps (P1-1): the backend calls a Nominatim-compatible provider configured by
`DOG_GEOCODING_BASE_URL` (default `https://nominatim.openstreetmap.org`),
`DOG_GEOCODING_USER_AGENT` (must identify Doghood with a real contact before
launch), timeouts, `DOG_GEOCODING_MIN_INTERVAL` (default `PT1S`, public
Nominatim max 1 req/s), `DOG_GEOCODING_CACHE_TTL` (default `PT24H`),
`DOG_GEOCODING_MAX_RESULTS` (5), `DOG_GEOCODING_ACCEPT_LANGUAGE` (`ru`) and
`DOG_GEOCODING_COUNTRY_CODES` (`ru`); `DOG_GEOCODING_ENABLED=false` disables
address search (endpoint returns `503 geocoding_unavailable`). The frontend
loads OSM raster tiles from `NEXT_PUBLIC_MAP_TILE_URL` (default
`https://tile.openstreetmap.org/{z}/{x}/{y}.png`; empty value disables tiles for
tests/offline use while keeping attribution). Public Nominatim/tile servers are
best-effort with no SLA: before launch review coverage/cost/licence/usage policy
and switch to a self-hosted or commercial provider for production scale.
Family access (P1-2) uses email invitations stored in `household_invitations`
and member roles in `household_members`; `DOG_HOUSEHOLD_INVITE_TTL` (default
`PT168H` = 7 days, max 30 days) and `DOG_HOUSEHOLD_INVITE_URL_BASE` (default
`http://localhost:3000/family`) configure the single-use invitation link
queued through the same transactional `email_outbox` (local Mailpit shows it).
Invitations are limited by `DOG_RATE_LIMIT_HOUSEHOLD_INVITE_USER_LIMIT/_WINDOW`
(default 10/hour per owner); only the invited email can accept/decline.

## Implemented API

| Method | Path | Auth | Purpose |
| --- | --- | --- | --- |
| GET | `/api/v1/health` | no | Liveness probe |
| POST | `/api/v1/auth/register` | no | Create unverified account + owner profile; queue a verification email (`201 {email, verificationSent}`) |
| POST | `/api/v1/auth/verify-email` | no | Confirm email with a single-use link token; returns a bearer session (`400 invalid_verification_token`) |
| POST | `/api/v1/auth/resend-verification` | no | Queue a new verification email; generic `202 {status:"accepted"}`, no email enumeration |
| POST | `/api/v1/auth/login` | no | Issue an opaque 12-hour bearer token (unverified → `403 email_not_verified`; blocked → `403 account_blocked`) |
| POST | `/api/v1/auth/logout` | yes | Revoke current session |
| GET | `/api/v1/cities?q=&limit=` | no | Public read: featured test cities by default; search across all cities of Russia |
| GET | `/api/v1/geo/search?q=&cityId=` | no | Public read: cached/throttled Nominatim-compatible address search (`{results:[{displayName,lat,lon}]}`; `400 invalid_filter`, `503 geocoding_unavailable`) |
| GET | `/api/v1/me` | yes | Current owner profile: account/city/locale, own phone/trust flags and P2-9 public profile fields (`username`, `displayName`, `bio`, signed `avatar`) |
| POST | `/api/v1/me/phone/request` | yes | Legacy email-code test mode (disabled by default; enable only with `DOG_PHONE_TEST_EMAIL_ENABLED=true`): request a 6-digit code delivered via the email outbox; otherwise `503 phone_test_mode_disabled` |
| POST | `/api/v1/me/phone/verify` | yes | Legacy email-code test mode: verify `{phone,code}`; `503 phone_test_mode_disabled` unless test mode is explicitly enabled; `400 phone_code_invalid` after wrong/expired code |
| POST | `/api/v1/me/phone/telegram/start` | yes | Create a one-time Telegram deep link for phone verification (`200 {status:"link_ready",botUsername,deepLink,expiresAt}`); cancels a previous pending link; rate-limited by `phone-code-user`; `503 telegram_unavailable` when the bot is not configured |
| GET | `/api/v1/me/phone/telegram/status` | yes | Poll phone verification state (`{status:"NONE"\|"PENDING"\|"EXPIRED"\|"FAILED"\|"VERIFIED",phone,phoneVerified,trustedPublisher,trustedSource,expiresAt,errorCode}`) |
| POST | `/api/v1/telegram/webhook` | no (Telegram) | Telegram Bot API webhook (`X-Telegram-Bot-Api-Secret-Token` required): handles `/start <token>` (binds Telegram user, asks to share contact) and `contact` updates (verifies only the sender's own phone, auto-grants trust, replies via Bot API); invalid secret `403 forbidden`, disabled bot `503 telegram_unavailable`, ignored updates return `200` |
| PATCH | `/api/v1/me/onboarding` | yes | Save city and locale |
| PATCH | `/api/v1/me/city` | yes | Change the owner's city (`{cityId}`) after onboarding |
| GET | `/api/v1/me/export` | yes | Download own data as JSON (`Content-Disposition: attachment`, `Cache-Control: no-store`, temporary signed attachment links, no secrets/other users) |
| POST | `/api/v1/me/delete` | yes | Irreversibly delete the account (`{password, confirmation:"УДАЛИТЬ"}`) and revoke all sessions; `204` |
| GET | `/api/v1/household` | yes | Family overview: members of caller's household, sent invitations, households shared with caller |
| POST | `/api/v1/household/invitations` | yes | Owner invites by email with role `FAMILY_ADMIN`/`MEMBER`; queues invite email, returns pending invitation `201` |
| GET | `/api/v1/household/invitations/{token}` | yes | Invited email previews pending invitation (owner email, role, expiry) |
| POST | `/api/v1/household/invitations/{token}/accept` | yes | Invited email accepts invitation and gains household role (`403 invitation_email_mismatch`, `409 invitation_expired/conflict/household_conflict`) |
| POST | `/api/v1/household/invitations/{token}/decline` | yes | Invited email declines pending invitation; `204` |
| DELETE | `/api/v1/household/invitations/{id}` | yes | Owner revokes own pending invitation; `204` |
| PATCH | `/api/v1/household/members/{memberUserId}` | yes | Owner changes member role between `FAMILY_ADMIN` and `MEMBER` |
| DELETE | `/api/v1/household/members/{memberUserId}` | yes | Owner removes a member; access to the owner's dogs is revoked immediately; `204` |
| GET | `/api/v1/notifications/settings` | yes | Notification preferences + push config (`configured`, public VAPID key, own subscription count); `Cache-Control: no-store` |
| PATCH | `/api/v1/notifications/preferences` | yes | Update all four topics × `{email,push}` preferences; returns updated settings (`400 validation_error` for missing/null fields) |
| POST | `/api/v1/notifications/push/subscriptions` | yes | Register/re-register a browser push subscription (`{endpoint,p256dh,auth}`; `201` new, `200` existing/transferred; `400 invalid_push_subscription`, `503 push_unavailable`, `409 push_subscription_limit`) |
| DELETE | `/api/v1/notifications/push/subscriptions` | yes | Remove caller's subscription by `{endpoint}` or all with `{}`/empty; `204` (foreign endpoints untouched) |
| POST | `/api/v1/dogs` | yes | Create a dog profile for the current owner |
| GET | `/api/v1/dogs` | yes | Caller's own dogs plus household-shared dogs; includes `accessRole` (`OWNER`/`FAMILY_ADMIN`/`MEMBER`) |
| GET | `/api/v1/dogs/{id}` | yes | Read dog profile if owner or household member (foreign/missing → `404 dog_not_found`) |
| PUT | `/api/v1/dogs/{id}` | yes | Update profile (owner or `FAMILY_ADMIN`; `MEMBER` → `403 forbidden`) |
| DELETE | `/api/v1/dogs/{id}` | yes | Delete dog + private health objects (owner only) |
| PATCH | `/api/v1/dogs/{id}/visibility` | yes | Owner enables/disables the public card (`{publicProfile}`) |
| PUT | `/api/v1/dogs/{id}/photo` | yes | Upload/replace profile photo (owner or `FAMILY_ADMIN`; antivirus scan + metadata stripping) |
| DELETE | `/api/v1/dogs/{id}/photo` | yes | Remove profile photo (owner or `FAMILY_ADMIN`, idempotent) |
| GET | `/api/v1/public/dogs?cityId=&q=&sex=&limit=&offset=` | no | Public read (P1-5): city-scoped directory of opt-in public dog cards (`q` matches name/breed, `sex` `MALE`/`FEMALE`/`UNKNOWN`, `limit` 1..50 default 20, `offset` 0..10000); guests must pass `cityId`, authenticated callers fall back to profile city; private cards and cards of blocked/deleted/un-onboarded owners are excluded; each card includes public `author` summary (P2-11, omitted when profile hidden); `400 city_required`/`invalid_filter` |
| GET | `/api/v1/public/dogs/{id}` | no | Public read: opt-in dog card for any visitor (including guests), only while enabled and the owner is active; includes public `author` summary (P2-11, null for hidden profile); hidden/blocked/missing return the same `404 dog_not_found` |
| POST | `/api/v1/dogs/{id}/attachments` | yes | Upload private health attachment (owner or `FAMILY_ADMIN`; antivirus scan + metadata stripping) |
| GET | `/api/v1/attachments/{id}/download-url` | yes | Fresh 5-minute signed URL for a health attachment accessible to owner or household member |
| GET | `/api/v1/dogs/{id}/health-events` | yes | List health journal entries (owner or household member, newest first) |
| POST | `/api/v1/dogs/{id}/health-events` | yes | Add a health journal entry (owner or `FAMILY_ADMIN`) |
| DELETE | `/api/v1/dogs/{id}/health-events/{eventId}` | yes | Delete entry + unlinked private attachment (owner or `FAMILY_ADMIN`) |
| GET | `/api/v1/reminders?dogId=` | yes | List reminders for accessible dogs (owner or household member) |
| POST | `/api/v1/reminders` | yes | Create a reminder in the caller's city time zone (owner or `FAMILY_ADMIN`) |
| POST | `/api/v1/reminders/{id}/complete` | yes | Complete an occurrence and schedule the next (any household role, including `MEMBER`) |
| DELETE | `/api/v1/reminders/{id}` | yes | Delete a reminder (owner or `FAMILY_ADMIN`) |
| GET | `/api/v1/places/categories` | no | Public read: fixed place-category taxonomy ordered for UI |
| GET | `/api/v1/places/nearby` | no | Public read: PostGIS radius search with category, text, attribute and verification filters |
| GET | `/api/v1/places/{id}` | no | Public read: place detail with source, optional import `sourceName`/`sourceReference` attribution, verification status, attributes and honest unknown fields; hidden/pending place returns 404 |
| POST | `/api/v1/places/suggestions` | yes | Suggest a new place in the owner's city; `PENDING` + hidden place for regular users, immediately `APPROVED` with place `USER_SUBMITTED` (not verified) for trusted publishers |
| GET | `/api/v1/places/suggestions` | yes | List the current owner's own suggestions and their statuses |
| POST | `/api/v1/places/{id}/reviews` | yes | Submit a review for a published non-demo place; `NEEDS_REVIEW` for regular users, immediately `PUBLISHED` for trusted publishers; response includes public `author` summary (P2-11) |
| GET | `/api/v1/places/{id}/reviews?limit=&offset=` | no | Public read: published reviews with average rating and public `author` summary (P2-11; null when profile hidden); no account id/email or storage keys |
| GET | `/api/v1/places/{id}/reviews/me` | yes | Current owner's own review (any moderation status) with own public `author` summary or `404 review_not_found` |
| GET | `/api/v1/places/{placeId}/comments?limit=&offset=` | no | Public read: published place comments newest first (default limit 20, max 50, offset 0..10000, invalid `400 invalid_filter`); includes public `author` summary (P2-11); hidden/missing place `404 place_not_found`; block-hidden authors excluded mutually for authenticated viewers |
| GET | `/api/v1/places/{placeId}/comments/mine` | yes | Caller's own comments for the place (any moderation status) with rejection reason/comment and own public `author` summary |
| POST | `/api/v1/places/{placeId}/comments` | yes | Comment on a publicly visible non-demo place (`{body}` 1..1000 chars); `NEEDS_REVIEW` for regular users, immediately `PUBLISHED` with `autoPublished=true` for trusted publishers; response includes public `author` summary; demo `400 comment_not_allowed`, hidden/missing `404 place_not_found`, rate-limited by `place-comment-user` |
| DELETE | `/api/v1/places/comments/{commentId}` | yes | Author deletes own place comment (`204`); foreign/missing `404 comment_not_found` |
| GET | `/api/v1/places/{placeId}/photos?limit=&offset=` | no | Public read: published place photos newest-first (`total`, `limit` 1..50 default 12, `offset` 0..10000, invalid `400 invalid_filter`), signed URL + metadata only (no storage keys/author ids/emails/filenames); hidden/missing place `404 place_not_found`; `public-read` rate limit (P2-13) |
| GET | `/api/v1/places/{placeId}/photos/mine` | yes | Caller's own place photos for the place in any moderation status with rejection reason/comment (P2-13) |
| POST | `/api/v1/places/{placeId}/photos` | yes | Upload one photo (`multipart file`, JPEG/PNG/WebP ≤10 MB, ClamAV fail-closed, EXIF/GPS/comment stripping, private storage; `201` photo in `NEEDS_REVIEW` with signed URL); not allowed for demo places (`409 place_photo_not_allowed`), max 6 active (pending+published) photos per place (`409 place_photo_limit_reached`), missing/hidden place `404 place_not_found`, invalid files `400`/`413`/`422`/`503`; `upload-user` 30/h; every upload is pre-moderated (P2-13) |
| DELETE | `/api/v1/places/{placeId}/photos/{photoId}` | yes | Author deletes own place photo in any status (`204`, private object removed after commit); foreign/missing photo `404 place_photo_not_found` (P2-13) |
| GET | `/api/v1/moderation/queue?type=&limit=&offset=` | moderator/admin | Pending publications (incl. `PLACE_SUGGESTION` with `place {…, sourceName, sourceReference}` for imported rows, `PLACE_COMMENT` with `placeComment {commentId, placeId, placeName, body}` and `COMMUNITY_COMMENT` with `communityComment {commentId, postId, postPreview, body, photos}`), oldest first, with `slaDueAt` and `overdue`; no submitter/importer identity |
| POST | `/api/v1/moderation/place-suggestions/{id}/approve` | moderator/admin | Publish the suggested card as `MODERATOR_VERIFIED` with the current date |
| POST | `/api/v1/moderation/place-suggestions/{id}/reject` | moderator/admin | Reject with body `{reason, comment?}`; reason is required and stored for the author |
| POST | `/api/v1/moderation/reviews/{id}/approve` | moderator/admin | Publish a pending review |
| POST | `/api/v1/moderation/reviews/{id}/reject` | moderator/admin | Reject a pending review with `{reason, comment?}` |
| POST | `/api/v1/lost-pet-reports` | yes | Create a LOST/FOUND report with approximate zone; `NEEDS_REVIEW` for regular users, immediately `ACTIVE` with expiry for trusted publishers |
| GET | `/api/v1/lost-pet-reports?cityId=&type=&limit=&offset=` | no | Public read: active non-expired reports of `cityId` (required for guests; fallback to profile city for authenticated callers without `cityId`); each report includes public `author` summary (P2-11, null for hidden profile) |
| GET | `/api/v1/lost-pet-reports/mine` | yes | Caller's own reports with statuses (incl. `EXPIRED`/`CLOSED`), rejection reason and own public `author` summary |
| GET | `/api/v1/lost-pet-reports/{id}` | no | Public read: report detail while active, closed or expired with public `author` summary (P2-11); hidden/pending ones return 404 |
| POST | `/api/v1/lost-pet-reports/{id}/close` | yes | Author closes an active report (resolved/owner found) |
| POST | `/api/v1/lost-pet-reports/{id}/extend` | yes | Author extends an active non-expired report once by +30 days (`DOG_LOST_PETS_EXTENSION_DAYS`); `409 report_already_extended`/`report_not_active`, foreign/missing `404` |
| PUT | `/api/v1/lost-pet-reports/{id}/photo` | yes | Author uploads/replaces the optional photo of a pending `FOUND`/no-profile report (or of an `ACTIVE` trusted auto-published report) (JPEG/PNG/WebP ≤10 MB, ClamAV fail-closed, EXIF/GPS stripping, private signed URL; `409 report_photo_not_allowed` for linked dog, `409 report_photo_locked` after regular publication) |
| DELETE | `/api/v1/lost-pet-reports/{id}/photo` | yes | Author removes the pending report photo and its private object; `204` idempotent, locked/foreign rules as above |
| POST | `/api/v1/moderation/lost-pet-reports/{id}/approve` | moderator/admin | Publish the report as `ACTIVE` with `publishedAt`/`expiresAt` |
| POST | `/api/v1/moderation/lost-pet-reports/{id}/reject` | moderator/admin | Reject a pending report with `{reason, comment?}` |
| POST | `/api/v1/community/posts` | yes | Create a text post in the owner's city feed; `NEEDS_REVIEW` for regular users, immediately `PUBLISHED` + community notification for trusted publishers |
| GET | `/api/v1/community/posts?cityId=&feed=&limit=&offset=` | no | Public city feed: published posts of `cityId` (required for guests; fallback to profile city for authenticated callers) or with explicit `cityId`, newest first; `feed=for-you` (authenticated, profile city needed) returns the composed personal feed — followed authors' published posts across cities first (`feedSource:"FOLLOWING"`), then city recommendations excluding followed authors and the viewer (`feedSource:"CITY_RECOMMENDED"`), with `PROMOTED` reserved for future ads; every post includes `photos`, `author {username,displayName,avatarUrl,avatarUrlExpiresAt,trustedPublisher}` and a block-aware `reactions` summary; invalid `feed` `400 invalid_filter`, guest `feed=for-you` `401 unauthenticated` |
| GET | `/api/v1/community/posts/mine` | yes | Caller's own posts with statuses, rejection reason/comment and `photos` (signed URLs; includes photos of rejected/pending posts for their author) |
| DELETE | `/api/v1/community/posts/{id}` | yes | Author deletes own post (any status); others get the same 404; comments, reactions, photos, quarantined uploads and their private storage objects are cascade-deleted |
| POST | `/api/v1/community/posts/{postId}/photos` | yes | Attach one photo (`multipart file`, JPEG/PNG/WebP ≤10 MB, ClamAV fail-closed, EXIF/GPS/comment stripping, private storage; `201` photo with signed URL). Allowed while the post is `NEEDS_REVIEW`, or on a `PUBLISHED` `autoPublished` post while its author is still trusted; max 4 per post; foreign/missing post `404 post_not_found`, wrong status/trust `409 post_photo_not_allowed`, fifth photo `409 post_photo_limit_reached`, invalid files `400`/`413`/`422` as uploads; rate-limited by `upload-user` |
| DELETE | `/api/v1/community/posts/{postId}/photos/{photoId}` | yes | Author deletes a photo from own post in any status (`204`, private object removed); foreign/missing post `404 post_not_found`, missing/already-deleted photo `404 photo_not_found` |
| GET | `/api/v1/community/posts/{postId}/comments?limit=&offset=` | no | Public read of published comments on a published post, oldest first; each comment includes its `author` summary, ordered signed `photos` (P2-10) and a `reactions` summary; hidden/missing/not-yet-published post `404 post_not_found`; block-hidden authors excluded mutually for authenticated viewers |
| POST | `/api/v1/community/posts/{postId}/comments` | yes | Comment on a published post (`{body}` 1..1000 chars); regular users get `NEEDS_REVIEW`, trusted publishers get immediately `PUBLISHED` with `autoPublished=true` and a notification to the post author; `404 post_not_found`, `400 validation_error`/`profile_city_required`, rate-limited by `community-comment-user` |
| GET | `/api/v1/community/comments/mine` | yes | Caller's own comments (any status) with rejection reason/comment and signed `photos` (P2-10, any status) |
| DELETE | `/api/v1/community/comments/{id}` | yes | Author deletes own comment (`204`); foreign/missing `404 comment_not_found`; reactions, comment-photo rows and comment quarantine rows are cascade-deleted and their private storage objects removed after commit |
| POST | `/api/v1/community/comments/{commentId}/photos` | yes | Attach one photo (`multipart file`, JPEG/PNG/WebP ≤10 MB, ClamAV fail-closed, EXIF/GPS/comment stripping, private storage; `201` photo with signed URL). Allowed while the comment is `NEEDS_REVIEW`, or on a `PUBLISHED` `autoPublished` comment while its author is still trusted; max 2 per comment; foreign/missing comment `404 comment_not_found`, wrong status/trust `409 comment_photo_not_allowed`, third photo `409 comment_photo_limit_reached`, invalid files `400`/`413`/`422` as uploads; rate-limited by `upload-user` |
| DELETE | `/api/v1/community/comments/{commentId}/photos/{photoId}` | yes | Author deletes a photo from own comment in any status (`204`, private object removed); foreign/missing comment `404 comment_not_found`, missing/already-deleted photo `404 comment_photo_not_found` |
| PUT | `/api/v1/community/posts/{postId}/reaction` | yes | Set or switch own reaction on a published post (`{reaction:"SUPPORT"\|"PAW"}`); `200 {targetId,targetType,counts:{SUPPORT,PAW},total,myReaction}`; idempotent repeat; pending/hidden/missing `404 post_not_found`, `400 validation_error`/`invalid_request`, rate-limited by `community-reaction-user` |
| DELETE | `/api/v1/community/posts/{postId}/reaction` | yes | Remove own reaction from a published post (idempotent); `200` updated summary with `myReaction:null`; pending/missing `404 post_not_found` |
| PUT | `/api/v1/community/comments/{commentId}/reaction` | yes | Set or switch own reaction on a published comment of a published post; same summary/errors as post reactions with `404 comment_not_found` and `targetType:"COMMUNITY_COMMENT"` |
| DELETE | `/api/v1/community/comments/{commentId}/reaction` | yes | Remove own reaction from a published comment (idempotent); `200` updated summary; pending/hidden/missing `404 comment_not_found` |
| GET | `/api/v1/profiles/{username}` | no | Public Instagram-like author profile: `{username,displayName,bio,trustedPublisher,avatar,postsCount,followersCount,followingCount,following,self}`; signed avatar URL only, no account UUID/email/phone/city/role/trust source; missing/deleted/disabled/blocked (either direction for authenticated viewer) `404 profile_not_found`; rate-limited by `public-read` |
| GET | `/api/v1/profiles/{username}/posts?limit=&offset=` | no | Published community posts of the profile author (newest first, `postsCount` = published only; pending/rejected never exposed); same public post shape/signed photos/author summary; unknown/hidden profile `404 profile_not_found`; rate-limited by `public-read` |
| POST | `/api/v1/profiles/{username}/follow` | yes | Follow an author (idempotent); `200 {following:true,followersCount,followingCount}`; self `400 follow_self`; missing/hidden `404 profile_not_found`; `follow-user` 60/h per follower; blocks remove follows in both directions |
| DELETE | `/api/v1/profiles/{username}/follow` | yes | Unfollow an author (idempotent); `200 {following:false,followersCount,followingCount}`; same self/missing/rate-limit rules |
| GET | `/api/v1/profiles/{username}/followers?limit=&offset=` | no | Public followers list newest-follow first: `{items:[{author, following, self}], total, limit, offset}` where `author` is the public summary; deleted/disabled profiles and authors hidden by mutual blocks are excluded before total/paging; guests get `following:false`/`self:false`; `limit` 1..50 default 20, `offset` 0..10000, invalid `400 invalid_filter`; hidden/missing profile `404 profile_not_found`; `public-read` rate limit (P2-12) |
| GET | `/api/v1/profiles/{username}/following?limit=&offset=` | no | Public following list newest-follow first with the same shape/filtering/paging/errors/rate limit (P2-12) |
| PATCH | `/api/v1/me/profile` | yes | Update own public profile `{username, displayName?, bio?}`: username normalized lowercase (3-30 `[a-z0-9._]`, starts/ends alphanumeric, no `..`), display name 1-80, bio 1-300 (plain text, optional newlines); `400 validation_error`, duplicate `409 username_taken`; `profile-update-user` 20/h; returns own `OwnerProfileResponse` |
| PATCH | `/api/v1/me/password` | yes | Change account password `{currentPassword, newPassword}` (new 8..128 chars): verifies current password (`403 invalid_password`), rejects same password (`400 password_unchanged`), updates BCrypt hash, keeps the current session and revokes all other sessions; `204`; `change-password-user` 5/h (hashed per-user identifier), raw passwords never logged |
| PUT | `/api/v1/me/profile/avatar` | yes | Upload/replace own avatar (`multipart file`, JPEG/PNG/WebP ≤10 MB, AV fail-closed, EXIF/GPS/comment stripping, private signed URL); returns own `OwnerProfileResponse`; `upload-user` limit; infected uploads quarantined under `avatarUserId` |
| DELETE | `/api/v1/me/profile/avatar` | yes | Remove own avatar (idempotent `200`), deleting the private object after commit; returns own `OwnerProfileResponse` with `avatar:null` |
| POST | `/api/v1/blocks` | yes | Block the author of currently public content (`{targetType, targetId}` with `COMMUNITY_POST`, `COMMUNITY_COMMENT`, `LOST_PET_REPORT`, `PLACE_REVIEW`, `PLACE_COMMENT` or `PUBLIC_DOG_CARD`); `201 {id,targetType,createdAt}` with no author/post identity; own `400 block_own_content`, pending/private/hidden/unknown `404 block_target_not_found`, duplicate `409 block_already_exists`; rate-limited by `block-user`; blocks apply mutually across all six surfaces (P2-1/P2-2/P2-4/P2-6) |
| GET | `/api/v1/blocks` | yes | Caller's own block records newest first (`[{id,targetType,createdAt}]`), no blocked user/post ids or emails |
| DELETE | `/api/v1/blocks/{id}` | yes | Remove caller's own block (`204`); foreign/missing `404 block_not_found` |
| POST | `/api/v1/moderation/place-comments/{id}/approve` | moderator/admin | Publish a pending place comment and notify its author |
| POST | `/api/v1/moderation/place-comments/{id}/reject` | moderator/admin | Reject a pending place comment with `{reason, comment?}`, notify the author |
| POST | `/api/v1/moderation/place-photos/{id}/approve` | moderator/admin | Publish a pending place photo and notify its author (P2-13) |
| POST | `/api/v1/moderation/place-photos/{id}/reject` | moderator/admin | Reject a pending place photo with `{reason, comment?}`, notify the author; author may appeal once within 14 days (P2-13) |
| POST | `/api/v1/moderation/community-posts/{id}/approve` | moderator/admin | Publish a pending community post |
| POST | `/api/v1/moderation/community-posts/{id}/reject` | moderator/admin | Reject a pending post with `{reason, comment?}` |
| POST | `/api/v1/moderation/community-comments/{id}/approve` | moderator/admin | Publish a pending community comment and notify the commenter and post author |
| POST | `/api/v1/moderation/community-comments/{id}/reject` | moderator/admin | Reject a pending comment with `{reason, comment?}`, notify the author |
| POST | `/api/v1/appeals` | yes | Author appeals a rejected publication (`{targetType, targetId, text}` with `COMMUNITY_COMMENT`/`PLACE_COMMENT` supported; once per publication within 14 days) |
| GET | `/api/v1/appeals/mine` | yes | Current author's appeals with status and decision note |
| POST | `/api/v1/reports` | yes | Report a published review, place comment, lost-pet report, community post/comment or public dog card (`{targetType, targetId, reason, comment?}`; hidden/private targets return `404 report_target_not_found`) |
| GET | `/api/v1/admin/overview` | admin | Counters: pending/overdue publications, open reports, submitted appeals, blocked users (deleted tombstones excluded), quarantined files |
| GET | `/api/v1/admin/publications?type=&state=&limit=&offset=` | admin | All publications with author email, status, rejection reason and SLA fields |
| GET | `/api/v1/admin/reports?status=&limit=&offset=` | admin | Reports queue with previews/emails (default `OPEN`; `status=ALL`) |
| POST | `/api/v1/admin/reports/{id}/resolve` | admin | Close report as `RESOLVED` with optional `{note}` |
| POST | `/api/v1/admin/reports/{id}/dismiss` | admin | Close report as `DISMISSED` with optional `{note}` |
| GET | `/api/v1/admin/appeals?status=&limit=&offset=` | admin | Appeals queue (default `SUBMITTED`; `status=ALL`) with target preview and appellant email |
| POST | `/api/v1/admin/appeals/{id}/uphold` | admin | Keep the rejection (`UPHELD`) with optional `{note}` |
| POST | `/api/v1/admin/appeals/{id}/overturn` | admin | Overturn rejection (`OVERTURNED`), publish the publication, optional `{note}` |
| GET | `/api/v1/admin/users?q=&status=&role=&limit=&offset=` | admin | Searchable users list (escaped ILIKE email search) with block info |
| PATCH | `/api/v1/admin/users/{id}/role` | admin | Change role `USER` ↔ `MODERATOR` (never `ADMIN` or self/other admins) |
| PATCH | `/api/v1/admin/users/{id}/trust` | admin | Grant/revoke trusted-publisher flag (`{trusted}`); manual grant works without phone, revoke works even with verified phone+email; audited as `USER_TRUST_GRANTED`/`USER_TRUST_REVOKED`; repeat action `409 admin_conflict` |
| POST | `/api/v1/admin/users/{id}/block` | admin | Block account with required `{reason}`; revokes all sessions |
| POST | `/api/v1/admin/users/{id}/unblock` | admin | Unblock account |
| GET | `/api/v1/admin/quarantine?status=&limit=&offset=` | admin | Quarantine metadata list (`QUARANTINED` default / `PURGED` / `ALL`; no storage keys or download URLs); targets include `dogId`, `lostPetReportId` or `communityPostId` |
| POST | `/api/v1/admin/quarantine/{id}/purge` | admin | Mark quarantined file purged, delete its private object, audit `QUARANTINE_PURGED` |
| POST | `/api/v1/admin/places/import` | admin | Import 1..100 real place candidates for the pilot launch city into the existing moderation flow (`{sourceName, sourceReference, places:[{name, categorySlug, address, lat, lon, description?, visitingRules?, phone?, website?, openingHours?}]}`): creates PENDING suggestions + hidden NEEDS_REVIEW places attributed to the calling ADMIN, skips exact duplicates (same city/category/name/address), rejects malformed batches atomically with `400 validation_error`; returns `{created, skipped, suggestionIds}` (no importer identity) |
| GET | `/api/v1/admin/launch-readiness` | admin | Production configuration report without secret values: `{ready, profile, passed, warnings, failed, checks:[{id, status: PASS|WARN|FAIL, title, detail}]}`; checks pilot city, DB password, S3 storage, demo fixtures, antivirus, rate limit, phone pepper, SMTP, sender domain, public HTTPS URLs, CORS, API docs disabled, geocoder, Telegram and Web Push (the last two are WARN when disabled; any FAIL blocks startup under `SPRING_PROFILES_ACTIVE=prod`) |
| GET | `/api/v1/admin/audit?limit=&offset=` | admin | Append-only audit journal newest first (actor, action, target ids, structured details); tombstoned actors/targets have emails hidden |

Example:

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"owner@example.com","password":"Sup3rSecret!"}'
# 201 {"email":"owner@example.com","verificationSent":true}
# Local dev: open http://localhost:8025 (Mailpit), copy the token from the link
# in the email (or open the link in the browser), then confirm:
curl -X POST http://localhost:8080/api/v1/auth/verify-email \
  -H 'Content-Type: application/json' \
  -d '{"token":"<token from the emailed link>"}'
```

Verification returns the same `AuthResponse` as login (`token`, `tokenType`,
`expiresAt`, `profile` with `emailVerified: true`). Use that `token` as
`Authorization: Bearer <token>`. Logging in before confirmation returns
`403 {"code":"email_not_verified", ...}` and issues no session. In the browser
the bearer token is kept in tab-scoped `sessionStorage["doghood-session-token"]`
(no `localStorage`, no cookie, no analytics); it survives page reloads and hard
navigations in the same tab and is validated on boot via `GET /api/v1/me`.
Invalid/expired tokens are discarded silently; logout, account deletion and
closing the tab clear it. To keep a tab logged in across closures the product
would need an httpOnly-cookie session decision (still open).

### Email confirmation (P0-1)

- `POST /api/v1/auth/register` creates an unverified account and queues a
  verification email in `email_outbox` inside the same transaction; it returns
  `201 {email, verificationSent:true}` and no session or token. Duplicate email
  stays `409 email_already_used`. Registration does not depend on SMTP being
  available at request time.
- A scheduled dispatcher sends outbox rows every 5 seconds by default
  (`doghood.notifications.email-dispatch-interval-ms`,
  `DOG_NOTIFICATIONS_SCHEDULING_ENABLED`) via SMTP (`spring.mail.*`,
  `DOG_MAIL_FROM`, `DOG_MAIL_FROM_NAME`). Failed sends stay queued with an
  attempt counter and stop after 5 attempts; the body is cleared after
  successful delivery. Recipient addresses, tokens and bodies are never logged.
  `/actuator/health` does not include the mail indicator by default
  (`DOG_HEALTH_MAIL_ENABLED=false`) so an SMTP outage cannot fail liveness.
- Verification links point to `DOG_AUTH_VERIFICATION_URL_BASE` (default
  `http://localhost:3000/verify-email`). Only a SHA-256 hash of the token is
  stored; raw tokens are 32 random bytes (base64url). Links are single-use and
  expire after `DOG_AUTH_VERIFICATION_TTL` (default 24 hours). Invalid, used or
  expired tokens return `400 invalid_verification_token` and leave the account
  unverified.
- `POST /api/v1/auth/verify-email {token}` marks the email verified and returns
  a normal session (`profile.emailVerified=true`). Unverified users cannot log
  in (`403 email_not_verified`) and sessions of unverified users are not
  accepted by session lookup.
- `POST /api/v1/auth/resend-verification {email}` always returns
  `202 {status:"accepted"}` for a valid email format — unknown, already verified
  and cooldown-limited addresses get no email and the same response. A new link
  is only queued for an existing unverified account after the resend cooldown
  (`DOG_AUTH_RESEND_COOLDOWN`, default 60 seconds from the latest token creation);
  issuing a new link invalidates earlier unused links.
- **Frontend:** `/verify-email` shows the pending "check your email" card with
  resend and generic feedback; `?token=` verifies once automatically and
  continues to `/onboarding` (or `/profile` if onboarding is complete); an
  invalid/expired link shows an error with a "request new link" action; opening
  `/verify-email` without parameters lets the user enter an email to request a
  new letter. `/login` shows the unverified-email hint with a resend link only
  for `email_not_verified`, never for wrong credentials.
- **Not in this slice:** production SMTP provider/sender domain/DNS choice and
  bounce/complaint handling remain open; password reset, email change and
  (until P1-3) multi-topic notification preferences were not part of P0-1 —
  email/Web Push topics are implemented in P1-3 below. Login/register/resend/
  verify rate limits were added later in P0-5.

### Moderation workflow, appeals, reports and admin panel (P0-2)

- **SLA:** pending publications get `slaDueAt = createdAt + 24 h`
  (`DOG_MODERATION_SLA_HOURS`, range 1..168). The moderator queue and admin
  publication list return `slaDueAt` and `overdue`; the admin overview shows
  pending and overdue counts. There is no automatic escalation to moderators yet
  (author/moderation-decision and appeal notifications are implemented in P1-3;
  SLA escalation notifications remain open); overdue items stay in the
  oldest-first queue and are highlighted.
- **Rejection reason:** every `.../reject` moderation endpoint requires
  `{"reason": "<code>", "comment": "optional 3..500 chars"}`. Reasons:
  `SPAM`, `OFF_TOPIC`, `INACCURATE`, `PERSONAL_DATA`, `OFFENSIVE`, `DUPLICATE`,
  `OTHER`; comments are trimmed and optional (3..500 chars). A blank/unknown
  reason is `400 validation_error`/`invalid_request`; missing body is
  `400 invalid_request`. Reason and comment are stored with the publication and
  appear in the author's own responses (`rejectionReason`, `rejectionComment`).
- **Appeals:** `POST /api/v1/appeals {targetType, targetId, text}` is allowed
  once per publication, only for the author, only while the publication is
  `REJECTED`, and only within `DOG_MODERATION_APPEAL_WINDOW_DAYS` (default 14)
  from the rejection time; `text` is trimmed 10..1000 chars. Foreign/unknown
  targets return the same `404 appeal_target_not_found`; non-rejected targets
  `409 appeal_not_allowed`; expired windows `409 appeal_window_expired`;
  duplicates `409 appeal_already_exists`. `GET /api/v1/appeals/mine` returns the
  author's appeals with status/note. Only `ADMIN` can decide via
  `POST /api/v1/admin/appeals/{id}/uphold` or `/overturn` (optional `note`
  3..500 chars); `UPHELD` keeps the rejection, `OVERTURNED` publishes the
  publication through its owning service (place suggestion becomes
  `APPROVED`/`MODERATOR_VERIFIED`, review `PUBLISHED`, lost-pet report `ACTIVE`
  with a fresh 30-day expiry, community post `PUBLISHED`). Decided appeals are
  final (`409 appeal_conflict`). The author sees the decision and note.
- **Reports:** `POST /api/v1/reports {targetType, targetId, reason, comment?}`
  targets published reviews, publicly readable lost-pet reports and published
  community posts. Reasons: `SPAM`, `OFF_TOPIC`, `INACCURATE`,
  `PERSONAL_DATA`, `OFFENSIVE`, `OTHER`; comment is optional 3..500 chars and
  required for `OTHER`. Own content is `400 report_own_content`; hidden/pending
  or missing targets are `404 report_target_not_found`; one report per
  reporter per publication (`409 report_already_exists`). Report responses do
  not expose reporter/author identity. Admins list reports with previews and
  emails (`default OPEN`, `status` filter, `ALL`), and close them with
  `POST /api/v1/admin/reports/{id}/resolve` or `/dismiss` (optional `note`
  3..500 chars). Closing a report does **not** modify the publication; content
  decisions stay in moderation/publications (for pending content) or require a
  separate takedown workflow that is not part of P0-2.
- **Users, moderators, blocks:** `GET /api/v1/admin/users` supports escaped
  `q` email search (max 120 chars), `status=ACTIVE|BLOCKED|ALL`,
  `role=USER|MODERATOR|ADMIN|ALL` and paging. `ADMIN` can change a non-ADMIN
  account between `USER` and `MODERATOR` (`PATCH .../role`). `ADMIN` role is
  never grantable/removable via API and `ADMIN`/self accounts cannot be
  blocked or changed (`409 admin_conflict`; requesting `ADMIN` is
  `400 validation_error`). Blocking requires a trimmed 3..500 char reason,
  sets `enabled=false`, records `blockedAt`/`blockedBy`/`blockReason` and
  revokes all sessions; blocked users get `401` on existing tokens and
  `403 account_blocked` after a correct password on login (wrong password
  stays `401 invalid_credentials`). Unblock sets `enabled=true`, clears block
  fields and does not restore old sessions.
- **Audit journal:** `moderation_actions` (append-only) now stores `details`
  (structured codes/ids only: `reason=<REASON>`, `appealId=<id>`,
  `USER->MODERATOR`, or null; no free-text notes or PII) and new actions for
  appeals, role changes, blocks/unblocks and report resolution. `GET
  /api/v1/admin/audit` (ADMIN-only) lists newest first with actor email/role
  and target email for user targets. Existing moderation decisions also write
  audit rows.
- **Admin panel API:** all `/api/v1/admin/**` endpoints require `ADMIN`
  (`403 forbidden` for moderators/users, `401` unauthenticated). Read-model
  queries live in `admin.repo.AdminReadRepository`; all writes go through
  `ModerationService`, `AppealService`, `ReportService` and `AdminUserService`.
  `GET /api/v1/admin/overview` returns pending/overdue publications, open
  reports, submitted appeals and blocked users. `GET
  /api/v1/admin/publications` lists all four publication types with type/state
  filters (`state=PENDING|PUBLISHED|REJECTED`) and author email; pending
  items are approved/rejected via the existing moderation endpoints.
- **Frontend:** `/moderation` shows SLA due/overdue text and an inline reject
  form (required reason + optional comment); author own lists (`/community`,
  `/lost-pets`, `/places/suggest`, own review on `/places/{id}`) show the
  rejection reason/comment and a single appeal form/status; published reviews,
  lost-pet feed cards and community feed posts offer a report form for other
  users' content. `/admin` (ADMIN-only; linked from `/profile` for admins) has
  overview cards and tabs: Жалобы (resolve/dismiss with optional note),
  Апелляции (uphold/overturn), Публикации (filters, SLA, approve, reject with
  reason), Пользователи (search/filters, role toggle, block with reason,
  unblock) and Журнал; all panels cover loading/empty/error/success/disabled
  states.
- **Limits / not in this slice:** no automatic SLA escalation notifications
  (P1), no automatic content takedown from a report (published content
  moderation beyond pending publications), no appeal withdrawal/threaded
  discussion, no audit export/retention policy (open), roles/ADMIN assignment
  remain operational SQL, and no email/push notifications about moderation
  decisions. Report/appeal submission limits were added later in P0-5.

### File security: antivirus, EXIF/GPS stripping and quarantine (P0-3)

- **Pre-storage scan:** every uploaded profile photo/health attachment is
  identified by magic bytes (client MIME/filename ignored), size-checked (10 MB),
  then scanned by antivirus before any transformation or storage. Profile photos
  accept JPEG/PNG/WebP; health attachments also accept PDF. Scanner unavailable →
  `503 file_scan_unavailable` and no rows/objects are created.
- **Antivirus:** ClamAV daemon via TCP INSTREAM (`DOG_FILES_ANTIVIRUS_MODE=clamav`
  default, `DOG_FILES_ANTIVIRUS_CLAMAV_HOST/PORT`, connect/read timeouts).
  `stream: OK` → clean; `stream: <signature> FOUND` → infected; errors, timeouts,
  EOF and malformed replies fail closed. `disabled` mode exists only for
  tests/diagnostics. Docker Compose starts `clamav/clamav:stable-debian` on port
  3310; production must point to a real ClamAV/provider endpoint and monitor
  signature updates.
- **Infected files:** rejected with `422 file_infected` (generic message, filename
  and signature never echoed). The raw rejected bytes are not stored in
  `attachments` and have no signed URL; with
  `DOG_FILES_ANTIVIRUS_QUARANTINE_ENABLED=true` (default) they are isolated in a
  private `quarantine/<uuid>.<ext>` prefix and recorded in `quarantined_files`
  (owner, dog, detected MIME, size, scanner signature, status
  `QUARANTINED`/`PURGED`, purge actor/time; original filename is not stored).
- **Metadata stripping (only sanitized bytes are stored):**
  - **JPEG:** losslessly removes APPn segments (EXIF/GPS/XMP/IPTC/ICC/vendor;
    standard JFIF APP0 is kept) and COM comments, rejects malformed/truncated/
    no-scan files, strips trailing data after EOI; scan data is preserved.
  - **PNG:** validates chunk CRCs and requires IHDR/IDAT/IEND; drops `eXIf`,
    `tEXt`, `zTXt`, `iTXt`, `tIME`, unknown ancillary chunks and trailing data;
    keeps critical and basic color/transparency chunks.
  - **WebP:** validates RIFF/chunks and an image chunk; removes `EXIF`, `XMP ` and
    `ICCP` chunks, clears matching `VP8X` flags and rewrites RIFF/chunk sizes;
    strips trailing bytes.
  - **PDF:** validated by signature and kept byte-for-byte (medical documents may
    be signed; PDFs carry no photo GPS EXIF), still antivirus-scanned and
    owner-private.
  - Structural errors → `400 invalid_file` without storage/DB rows.
- **Persistence:** `V13__file_security.sql` adds
  `attachments.antivirus_checked_at` and `attachments.metadata_stripped`; stored
  `sizeBytes` is the sanitized size. `quarantined_files` is owner/dog-scoped with
  cascade cleanup on dog deletion (quarantine object deleted after commit).
  `S3StorageService` retries transient S3 transport errors for bucket setup and
  PUTs.
- **Admin quarantine:** `GET /api/v1/admin/quarantine` (ADMIN-only; default
  `QUARANTINED`, `status=PURGED|ALL`, paging) returns metadata with owner email
  and never a storage key or download URL. `POST
  /api/v1/admin/quarantine/{id}/purge` marks `PURGED`, removes the private object
  after commit, appends `QUARANTINE_PURGED` to the audit journal and returns `409
  quarantine_conflict` on repeat. `/api/v1/admin/overview` includes
  `quarantinedFiles`. Admin `/admin` has a «Карантин» tab with confirm/cancel and
  metadata-only cards; `/dog/{id}` and health upload hints explain antivirus and
  EXIF/GPS removal; upload errors are localized (`file_infected`,
  `file_scan_unavailable`, `invalid_file`).
- **Limits / not in this slice:** production AV engine hosting/signature
  monitoring, quarantine auto-retention/auto-purge and any admin release of
  quarantined bytes (only purge), human media-moderation queue for photos/health
  documents beyond automated scanning and privacy, and PDF metadata rewriting
  remain open.

### Account deletion and data export (P0-4)

- **Export endpoint:** `GET /api/v1/me/export` requires authentication and
  returns `200 application/json` with `Content-Disposition: attachment;
  filename="doghood-export-YYYY-MM-DD.json"` (UTC date), `Cache-Control:
  no-store` and CORS `Access-Control-Expose-Headers: Content-Disposition` so the
  browser can save the server-named file. `exportVersion` is `1`; the JSON
  contains `generatedAt`, a `notice`, `account` (id, email, role,
  emailVerified, createdAt, onboardingCompleted, locale, city), `dogs`,
  `attachments`, `healthEvents`, `reminders` (with completion history),
  `placeSuggestions`, `placeReviews`, `lostPetReports`, `communityPosts`,
  `appeals` and `reportsSubmitted`. Each attachment includes a temporary signed
  `downloadUrl` + `downloadUrlExpiresAt` (`DOG_ACCOUNT_EXPORT_FILE_LINK_TTL`,
  default 1 hour, range 5 minutes..24 hours) and never a `storageKey`.
- **Never exported:** password hashes, sessions/tokens, verification tokens,
  other users' personal data, emails/previews of other authors, quarantine rows
  or quarantined/infected uploads. Export responses are read directly from the
  caller's own rows through `AccountExportRepository`; rejected own
  publications are included with their rejection reason/comment for transparency.
- **Deletion endpoint:** `POST /api/v1/me/delete` with `{password,
  confirmation}` where `confirmation` must equal `УДАЛИТЬ` after trimming.
  Missing/blank fields → `400 validation_error`; wrong phrase → `400
  confirmation_mismatch`; wrong password → `403 invalid_password`; unauthenticated
  → `401`. The current password is re-verified before any change. Success is
  `204 No Content`; the account and sessions are gone immediately (no 30-day
  grace period in this technical default).
- **What is erased in the same transaction:** owner profile, auth sessions,
  email verification tokens, dogs (cascading attachments, health events,
  reminders and completion history), owned attachments and quarantine rows,
  place suggestions (and their created place cards only when no other owner has
  reviewed that place — a card reviewed by other users stays as shared,
  non-personal data while the suggestion row is removed), own reviews, lost-pet
  reports, community posts, own appeals, own reports, and queued `email_outbox`
  rows for that recipient email. Private S3 objects (attachments and quarantined
  uploads) are deleted after commit; deletion is best-effort with transient
  retries and gaps are logged without PII (an orphan-object reconciliation job is
  an operational follow-up).
- **Tombstone / retention:** the `app_users` row is replaced by a non-personal
  tombstone (same id for referential integrity, email
  `deleted+<uuid>@deleted.invalid`, random unguessable BCrypt hash, role `USER`,
  `enabled=false`, `deleted_at`, block fields `account_deleted`). The original
  email is freed and can be registered again as a completely new account, while
  old credentials/sessions/reset links cannot authenticate. `V14__account_lifecycle.sql`
  adds `app_users.deleted_at` with consistency checks and extends the audit
  action list with `ACCOUNT_DELETED`; audit rows for the deletion and for
  retained moderation/report history keep only ids, action codes and timestamps.
  Admin projections hide tombstoned emails (`NULL` instead of the placeholder)
  and exclude tombstones from user search/lists, blocked counters and
  role/block mutations; other users' rows referencing the deleted account remain
  intact. The exact legal retention list and any future grace period remain
  open product/legal questions; currently no personal data beyond the anonymized
  technical ids is retained.
- **Storage/transaction details:** erasure SQL lives in
  `AccountErasureRepository` (owner-scoped deletes), the export projection in
  `AccountExportRepository`, orchestration in `AccountDeletionService` /
  `AccountExportService`; `S3StorageService.deleteQuietly` retries transient
  `SdkException`s for object deletion.
- **Frontend:** `/profile` has an «Экспорт данных» card (button with
  loading/disabled/success/error states that downloads the JSON via an
  authenticated fetch and blob save) and an «Удаление аккаунта» danger zone with
  current-password + `УДАЛИТЬ` confirmation form, client validation, server
  errors (`invalid_password`, `confirmation_mismatch`), cancel, disabled state
  and a final «Аккаунт удалён» screen clearing the in-memory session.
- **Tests/live:** `AccountLifecycleIntegrationTest` (3 Testcontainers
  Postgres+MinIO tests: export coverage/headers/temporary links/no secrets,
  deletion/validation/tombstone/S3 cleanup/audit/admin hiding/email reuse with a
  quarantined object, shared place preservation); Playwright
  `tests/account.spec.ts` covers export retry/download and deletion validation/
  server error/cancel/success on mobile+desktop. Live check against real
  backend+PostgreSQL+MinIO+ClamAV passed 163 assertions (full owner footprint
  export, real temporary links, invalid delete requests, tombstone, S3 object
  removal, admin projections/audit, email reuse and clean backend logs).
- **Limits / not in this slice:** no 30-day recovery/grace period, no physical
  purge of anonymized audit/moderation history beyond keeping only ids (legal
  retention policy open), no background reconciliation for orphaned S3 objects
  after a failed post-commit delete, no email notification about deletion, and
  no self-service email/audit export beyond the account data export.

### Rate limiting, anti-spam and public read access (P0-5)

- **Storage/algorithm:** `V15__rate_limiting.sql` adds `rate_limit_buckets`
  (`bucket_key`, `window_start`, `counter`, `updated_at`). `RateLimitService`
  performs one atomic PostgreSQL `INSERT ... ON CONFLICT DO UPDATE ... RETURNING`
  per checked request (fixed window), shared by all application instances. No
  raw IP, email or user id is stored: the bucket key is
  `<rule>:<scope>:<HMAC-SHA256(pepper, identifier)>` (≤128 chars). Set a unique
  `DOG_RATE_LIMIT_PEPPER` in production. Attempts are counted in a separate
  short `REQUIRES_NEW` transaction so failed validation/business rollbacks never
  erase the attempt. Old buckets are cleaned opportunistically (older than 8
  days, safely above the maximum 7-day window). Database errors fail closed
  (request errors, not silent bypass).
- **429 contract:** exceeding a limit returns
  `429 {"code":"rate_limited","message":"Too many requests; please retry later"}`
  with `Retry-After` (seconds), `X-RateLimit-Limit`, `X-RateLimit-Remaining: 0`
  and `X-RateLimit-Reset` (epoch seconds). The frontend maps `rate_limited` to
  «Слишком много запросов. Попробуйте чуть позже.».
- **Default rules** (all configurable via `DOG_RATE_LIMIT_<RULE>_LIMIT` /
  `DOG_RATE_LIMIT_<RULE>_WINDOW`, max window 7 days):

  | Rule | Default | Scope |
  | --- | --- | --- |
  | `register-ip` / `register-email` | 10/h / 3/h | `POST /api/v1/auth/register` per socket IP / normalized email |
  | `login-ip` / `login-email` | 30/5 min / 10/15 min | `POST /api/v1/auth/login` per IP / normalized email (all attempts, before password check) |
  | `resend-ip` / `resend-email` | 10/h / 3/h | `POST /api/v1/auth/resend-verification` per IP / normalized email (existing generic 202 + 60 s cooldown remain) |
  | `verify-ip` | 60/15 min | `POST /api/v1/auth/verify-email` per IP (invalid tokens count too) |
  | `public-read` | 120/min | public GET allowlist below, per anonymous IP or authenticated user |
  | `public-dog-search` | 30/min | `GET /api/v1/public/dogs` per anonymous IP or authenticated user, stacked on `public-read` (P1-5 anti-scraping) |
  | `public-dog-card` | 60/min | `GET /api/v1/public/dogs/{id}` per anonymous IP or authenticated user, stacked on `public-read` (P1-5 anti-scraping) |
  | `community-post-user`, `lost-pet-user`, `place-suggestion-user`, `review-user` | 10/h each | creating the corresponding publication per authenticated user |
  | `report-user` / `appeal-user` | 20/h / 10/h | submitting reports / appeals per authenticated user |
  | `block-user` | 30/h | blocking an author via a community post, comment, lost-pet report, place review or public dog card (`POST /api/v1/blocks`) per authenticated user (P2-1/P2-2/P2-4) |
  | `community-comment-user` | 30/h | creating a comment on a community post per authenticated user (P2-4) |
  | `community-reaction-user` | 120/h | setting/switching/removing a reaction on a community post or comment per authenticated user (P2-5) |
  | `place-comment-user` | 20/h | creating a comment on a place card per authenticated user (P2-6) |
  | `change-password-user` | 5/h | password-change attempts per authenticated user (hashed identifier; D1 settings) |
  | `phone-code-user` / `phone-code-phone` | 5/h / 5/h | requesting a Telegram verification link per authenticated user / processing a phone contact for a normalized phone number (also used by the legacy email-code test mode) (P2-3, P2-7) |
  | `upload-user` | 30/h | dog photo, health attachment, lost-pet report photo, community post photo, community comment photo and profile avatar uploads per authenticated user (before file validation/scan; P2-8/P2-9/P2-10 reuse it) |
  | `follow-user` | 60/h | following/unfollowing an author (`POST/DELETE /api/v1/profiles/{username}/follow`) per authenticated user (P2-9) |
  | `profile-update-user` | 20/h | updating own public profile (`PATCH /api/v1/me/profile`) per authenticated user (P2-9) |
  | `household-invite-user` | 10/h | family invitations sent by the household owner per user (P1-2) |

- **Public read allowlist (GET only, `permitAll`):** `/api/v1/cities`,
  `/api/v1/places/categories`, `/api/v1/places/nearby`, `/api/v1/places/{id}`,
  `/api/v1/places/{id}/reviews` (published only, with public `author` summary:
  username/display name/avatar/trusted badge, never account id/email),
  `/api/v1/places/{id}/comments` and `/api/v1/places/{id}/photos` (published
  comments/photos of a publicly visible non-demo place only; photos expose signed
  URLs and metadata, never account ids/emails/keys),
  `/api/v1/public/dogs` (city-scoped opt-in directory; P1-5),
  `/api/v1/public/dogs/{id}` (opt-in; hidden, blocked-owner and missing look like
  the same `404 dog_not_found`), `/api/v1/community/posts` (published only),
  `/api/v1/profiles/{username}`,
  `/api/v1/profiles/{username}/posts`,
  `/api/v1/profiles/{username}/followers` and
  `/api/v1/profiles/{username}/following` (public profiles, published posts and
  public follower/following lists; blocked/deleted/disabled profiles hidden),
  `/api/v1/lost-pet-reports` (active, non-expired only) and
  `/api/v1/lost-pet-reports/{id}` (active/closed/expired; pending/rejected 404).
  City feeds require `?cityId=<uuid>` for anonymous visitors (missing →
  `400 city_required`; malformed/unknown → `400 invalid_filter`); authenticated
  callers without `cityId` keep the profile-city fallback. Public responses
  never include author ids/emails or `storageKey`. Writes, own lists
  (`/mine`, `/reviews/me`), suggestions, profile, dogs/health/reminders,
  attachments, appeals, reports, moderation, admin, export/deletion remain
  authenticated (`401 unauthenticated`).
- **Anti-spam baseline:** P0-5 adds per-IP/per-email/per-user throttling on top
  of existing pre-moderation of every publication, input validation/length
  limits, one-review-per-place / one-report-per-target / one-appeal-per-post
  constraints, mandatory rejection reasons, reports and blocks. No CAPTCHA,
  device fingerprint or ML spam classifier is implemented; `public-read` is a
  baseline per-IP limit, while P1-5 adds dedicated `public-dog-search` and
  `public-dog-card` anti-scraping buckets, a city-scoped directory (no
  nationwide listing) and capped paging. Production edge/WAF/CAPTCHA tuning
  remains open.
- **Frontend:** `/map`, `/places/{id}`, `/community`, `/lost-pets`, `/dogs` and
  `/dogs/{id}` open without login. Guests choose a city in `PublicCityChooser`
  (reusing `CityPicker` over the public cities API) before loading a city feed,
  the public dog directory or map center; publishing/review/report/appeal/close
  controls are replaced by a login CTA; `/community/new`, `/lost-pets/new`,
  `/places/suggest` and private areas still ask to sign in. The public dog
  directory `/dogs` searches and filters opt-in cards, and `/dogs/{id}` shows the
  same generic unavailable state when hidden/blocked/missing plus a report form
  for authenticated visitors (login CTA for guests).
- **Tests/live:** `RateLimitIntegrationTest` (7 tests: register IP/email, login
  email/IP, resend/verify, public-read IP/user buckets, all content rules,
  upload rule; header/body checks and hashed-key checks) and
  `PublicReadIntegrationTest` (4 tests: places/reviews, opt-in dog card,
  community/lost-pet city feeds + pending hiding, private endpoint matrix).
  Full `mvnw verify` passes **62 tests**. Playwright `tests/public-read.spec.ts`
  (guest feeds, 429 retry, guest dog card) and updated suite pass **78 tests**
  (mobile + desktop). Live check against real backend + PostgreSQL V15 + MinIO +
  ClamAV passed **177 assertions** using explicit small P0-5 env overrides
  (`DOG_RATE_LIMIT_PUBLIC_READ_LIMIT=25`, `...LOGIN_EMAIL_LIMIT=3`,
  `...REGISTER_IP_LIMIT=6`, content limits 1–2) to exercise 429/Retry-After and
  public/anonymous isolation without waiting for the production windows; bucket
  rows contained only HMAC hashes and logs contained no PII/tokens/passwords.
- **Limits / not in this slice:** production thresholds/WAF/CDN/edge anti-bot
  policy, CAPTCHA or smarter spam scoring, trusted-proxy forwarded-header
  configuration, distributed limiter outside PostgreSQL and public read
  caching remain operational/product follow-ups.

### Maps: OpenStreetMap view and address geocoder (P1-1)

- **Provider research/constraints (checked 2026-12-24):** OpenStreetMap data is
  ODbL (attribution + share-alike for derived data, https://www.openstreetmap.org/copyright).
  The community tile server `tile.openstreetmap.org` is best-effort without SLA:
  correct HTTPS URL, visible attribution, accurate Referer/User-Agent, respecting
  HTTP caching (≥7 days fallback), no bulk/prefetch/offline downloading; the
  public Nominatim server allows max 1 request/second per application, requires
  a valid identifying User-Agent, proxy and caching, forbids autocomplete and
  bulk/systematic geocoding, and has no SLA. Both services may change policy or
  be unavailable; production must review coverage, cost/licence and either
  self-host or use a commercial OSM-derived provider.
  Leaflet 1.9.4 (BSD-2-Clause) is used as the client map library.
- **Backend geocoding module (`com.doghood.geocoding`):**
  `GET /api/v1/geo/search?q=&cityId=` is a public GET in the P0-5 allowlist
  and counted in the `public-read` rate limit bucket. `GeocodingService`
  validates `q` (trimmed 3..160 chars, no control chars) and optional `cityId`
  (valid existing city; malformed/unknown → `400 invalid_filter`), then
  `NominatimGeocoder` proxies to `<base-url>/search` with
  `format=jsonv2&limit=5&countrycodes=ru&accept-language=ru&q=<city, address>`
  (city name is prepended when `cityId` is supplied; without it the query is
  sent as-is) and the configured identifying `User-Agent`/`Accept` headers.
  Upstream requests are globally throttled (`min-interval`, default 1 s;
  requests that would wait >1.5 s fail fast with `503 geocoding_unavailable`),
  results (including empty lists) are cached in memory for `cache-ttl` (24 h
  default, bounded cache), malformed JSON/timeouts/non-200 upstream responses
  return generic `503 geocoding_unavailable`, and queries/upstream bodies are
  never logged or echoed in errors. `DOG_GEOCODING_ENABLED=false` makes the
  endpoint return `503 geocoding_unavailable` without upstream calls.
  No autocomplete: the frontend only calls the geocoder on explicit submit.
- **Frontend (Leaflet):** `/map` renders an interactive `DogMap` (Leaflet
  `circleMarker` anchor + result markers, popups with links to place cards,
  no default marker image assets, `animate:false` updates and clean
  `map.stop()/remove()` on unmount). Tile layer uses
  `NEXT_PUBLIC_MAP_TILE_URL` (default `https://tile.openstreetmap.org/{z}/{x}/{y}.png`;
  empty disables tiles for automated tests/offline while keeping attribution).
  Attribution control always shows `© OpenStreetMap contributors` linked to
  the OSM copyright page; map metadata also links «Сообщить об ошибке на карте»
  (`https://www.openstreetmap.org/fixthemap`). No offline/prefetch/download
  feature, no restrictive Referrer-Policy is added, and tiles are loaded
  directly by the browser so HTTP caching headers are honored.
- **Address search UI:** a separate «Поиск по адресу» card appears in the
  «Точка поиска» flow. The input is enabled after a city is selected (profile
  city for signed-in users, guest city chooser for anonymous visitors); an
  explicit «Найти адрес» button calls the backend proxy with `q` + `cityId`,
  shows loading/error/empty/result states (localized `geocoding_unavailable`
  and `400 invalid_filter` errors), lists up to 5 `display_name` results as
  buttons, and selecting one sets a new anchor kind `address` (status text
  says coordinates came from OpenStreetMap), immediately runs the existing
  PostGIS nearby place search from those coordinates, and shows both anchor and
  place markers on the map. Place-list search, filters, pagination, guest city
  chooser and geolocation behavior from P0-5 remain.
- **Attribution/links:** `© OpenStreetMap contributors` (ODbL) is shown on the
  map; geocoder result list is sourced from the same OSM data; the UI links to
  the OSM copyright and "report a map issue" pages.
- **Tests/live:** `NominatimGeocoderTest` (4 unit tests with a local HTTP stub:
  request params/User-Agent/Accept-Language, valid-result mapping with malformed
  item skipping, cache reuse/normalization, throttle/busy rejection, upstream
  errors/timeouts/malformed/disabled fail-closed); `GeocodingIntegrationTest`
  (3 Testcontainers Postgres tests with a static local stub: anonymous city
  prefix + headers + cache, invalid query/city 400 matrix without upstream calls,
  upstream 503/empty/POST-protected/private-401); `RateLimitIntegrationTest`
  also verifies `/geo/search` shares the public-read bucket. Full `./mvnw -B
  verify` passed **69 tests, 0 failures**. Playwright `tests/map.spec.ts` (2
  scenarios × mobile/desktop: guest selects city, validates short address,
  submits explicit geocoder request, chooses a result, verifies nearby request
  coordinates, Leaflet container/attribution/markers with tiles disabled and
  no OSM tile requests; localized unavailable/empty geocoder retry) plus the
  existing suite passed **82 tests**; lint/typecheck/build 0. Playwright
  `webServer.env` sets `NEXT_PUBLIC_MAP_TILE_URL=""` so tests never hit public
  OSM tile servers.
- **Live:** real backend + PostgreSQL + local Nominatim-compatible HTTP stub
  (no external Nominatim call) with `DOG_GEOCODING_BASE_URL` pointing to the
  stub, identifying test `User-Agent`, `DOG_GEOCODING_MIN_INTERVAL=PT1S`,
  `DOG_GEOCODING_CACHE_TTL=PT24H`: 40 assertions passed (anonymous address
  search with city prefix/provider params/User-Agent, normalized cache reuse,
  ~1 req/s throttle delay, empty result, validation 400s without upstream calls,
  upstream failure and malformed response → generic 503, public GET-only and
  private 401 checks, clean logs). Backend stopped, port 8080 free, rate-limit
  buckets cleaned; the local geocoder stub closed and no external Nominatim call
  was made.
- **Limits / not in this slice:** no reverse geocoding/click-on-map pin, no
  route navigation (only the existing optional external route template), no
  geocoder autocomplete, no map clustering/caching proxy, no self-hosted
  Nominatim/tile stack, and no real-place coverage verification for
  Новосибирск yet. Default public Nominatim/tiles remain a pre-launch technical
  fallback (no SLA); configure a self-hosted/commercial provider before launch
  and complete the open question #2 coverage/cost/licence check. Geocoder cache
  is per-instance in memory (bounded, resets on restart); coordinate queries are
  not stored in the database.

### Family access: invitations and household roles (P1-2)

- **Model:** every user's own dogs form their household (the owner has the
  implicit `OWNER` role). `V16__household_access.sql` adds
  `household_members` (`owner_id`, `member_user_id`, role `FAMILY_ADMIN` or
  `MEMBER`, unique `(owner_id, member_user_id)`, not-self check) and
  `household_invitations` (owner, normalized invitee email, role, SHA-256 token
  hash, status `PENDING`/`ACCEPTED`/`DECLINED`/`REVOKED`/`EXPIRED`, created/
  expires/responded timestamps, lowercase email check, partial unique pending
  index per owner+email). The `OWNER` role is never stored in member rows; a
  user may join several households and still owns their own household/dogs.
- **Permission matrix (server-enforced by `DogAccessService`):**
  - `OWNER` — read/edit dog profile, photo, health journal/attachments,
    reminders, visibility/public card, delete dog, link own dog to lost-pet
    report, manage household invitations/roles/removals.
  - `FAMILY_ADMIN` — read everything shared + edit dog profile, upload/remove
    photo, create/delete health events and attachments, create/complete/delete
    reminders; cannot change public visibility, delete the dog or manage
    household access.
  - `MEMBER` — read dog profile/photo, health journal/attachments and reminders,
    mark reminders completed, and link a shared dog in their own lost-pet report;
    all creates/edits/deletes (except report creation) and access management are
    rejected. Any household role may link a shared dog in its own lost-pet
    report (dog profile is not modified).
  - Missing/foreign dog remains indistinguishable `404 dog_not_found`; a known
    shared dog with insufficient role returns `403 {"code":"forbidden"}`.
    `DogResponse` adds `accessRole` (`OWNER`/`FAMILY_ADMIN`/`MEMBER`); shared
    dogs appear in `GET /api/v1/dogs` for members.
- **Invitations:** `POST /api/v1/household/invitations {email, role}` is available
  to any authenticated owner for their own household; email is trimmed/lowercased,
  validated (max 320), role must be `FAMILY_ADMIN` or `MEMBER`. Self-invite,
  inviting an existing member, duplicate active pending invite, more than 20
  active pending invites or 20 members return `409 household_conflict`; invalid
  fields return `400 validation_error`. A single-use random 32-byte token
  (only SHA-256 hash stored) expires after `DOG_HOUSEHOLD_INVITE_TTL` (default
  `PT168H` = 7 days, max 30 days). The invitation email is queued in the existing
  transactional `email_outbox` in the same transaction with a link
  `<DOG_HOUSEHOLD_INVITE_URL_BASE>?invite=<raw token>` (default
  `http://localhost:3000/family`); raw tokens are only in the email body
  (cleared after delivery), never in API responses, DB or logs. `POST
  /api/v1/household/invitations` is rate-limited by new rule
  `household-invite-user` (default 10/hour per owner, configurable via
  `DOG_RATE_LIMIT_HOUSEHOLD_INVITE_USER_LIMIT/_WINDOW`).
- **Accept/decline/preview:** `GET /api/v1/household/invitations/{token}`,
  `POST .../accept`, `POST .../decline` require an authenticated user whose email
  (case-insensitive) equals the invitee email; others get `403
  invitation_email_mismatch`. Unknown token → `404 invitation_not_found`;
  expired pending → `409 invitation_expired`; already accepted/declined/revoked
  → `409 invitation_conflict`. Accept creates the membership and marks the
  invitation `ACCEPTED` in one transaction (pessimistic lock prevents double
  accept). Expired pending invites are reported as `EXPIRED` and allow the owner
  to invite the same email again. `DELETE /api/v1/household/invitations/{id}` is
  owner-only and revokes only pending own invites (`404 invitation_not_found`
  for foreign/unknown, `409` when already handled/expired).
- **Owner overview and member management:** `GET /api/v1/household` returns
  `{members:[{userId,email,role,joinedAt}], invitations:[{id,email,role,status,
  createdAt,expiresAt,respondedAt}], sharedWithMe:[{ownerId,ownerEmail,role,
  joinedAt}]}`. `PATCH /api/v1/household/members/{memberUserId}` changes role
  between `FAMILY_ADMIN`/`MEMBER`; `DELETE` removes the member. Both are scoped
  by `owner_id = caller.id`, so family admins/members cannot modify the owner's
  household (`404 household_member_not_found`); removal revokes access on the
  next request.
- **Files/ownership with household:** uploads by a family admin are stored under
  the dog owner's `owner_id` (attachments/quarantine belong to the household/dog
  owner), while `health_events.created_by`/`reminder_completions.completed_by`
  keep the actual actor user id. Attachment/photo/health download checks use dog
  access rather than uploader id: all household roles may read shared health
  attachments/photos (private to household, not public); foreign users still
  get `404 attachment_not_found`. `HealthService`, `ReminderService`,
  `LostPetReportService` allows any household role to link a shared dog in the
  caller's own lost-pet report (`requireReadAccess`); `DogService` all use `DogAccessService` read/write/owner access checks.
- **Account lifecycle integration:** account deletion removes
  `household_members` where the user is owner or member, and
  `household_invitations` owned by or addressed to that email. Deleting a member
  account keeps the owner's shared dog, attachments and health records (actor
  ids become the existing anonymized tombstone id; no cascade on shared dog
  data); deleting an owner account deletes their dogs and all household links.
  Account export still contains only dogs owned by the exporter (shared dogs are
  not copied into a member's export) — documented limitation/open follow-up.
- **Frontend:** `/family` (linked from `/profile` for every owner) shows family
  members, invites sent and households shared with the caller; owner can invite
  (email + role), change role, remove a member with confirm/cancel, revoke a
  pending invitation; invitation link `/family?invite=<token>` shows guest
  login/register prompt (login supports safe relative `next` redirect back to the
  invite link) or logged-in preview with accept/decline; all states loading/
  error/empty/success/disabled and Russian error mapping. Dog list shows role
  badges for shared dogs; `/dog/{id}` hides/read-only disables photo upload,
  profile edit, visibility, delete and shows family access note for non-owners;
  health page hides create/delete for `MEMBER`; reminders page hides create/delete
  for `MEMBER` while keeping «Отметить выполнение» for all roles; rules copy
  notes for members are shown.
- **Tests/live:** `HouseholdIntegrationTest` (4 Testcontainers Postgres+MinIO
  tests: invite email/outbox/token/accept + MEMBER read-only matrix + reminder
  completion + outsider isolation; FAMILY_ADMIN edit/photo/health/reminder care
  + visibility/delete/access-management 403s + demote/promote; decline/revoke/
  expire/remove/re-invite owner-controlled flows; member/owner account deletion
  cleanup with shared dog integrity). `RateLimitIntegrationTest` adds
  `household-invite-user` limiter test. Full backend `./mvnw -B verify` passed
  **74 tests**. Playwright `tests/family.spec.ts` (2 scenarios ×2
  projects: owner invite/role/remove/revoke flow; guest email link → login safe
  `next` → accept → shared dog list → read-only dog/health UI) plus full suite
  passed **86 tests**; lint/typecheck/build 0. Live check ran real backend +
  PostgreSQL V16 + MinIO + ClamAV: **118 assertions passed** (real invitation
  email/outbox link + SHA-256-only DB storage + 7-day TTL/validation/conflicts,
  invited-email-only preview/accept/single-use, overviews/roles/shared lists,
  MEMBER read/complete vs 403 writes, FAMILY_ADMIN edit/photo via real ClamAV +
  health/reminders/attachment reads + owner-only 403s, demote/remove immediate
  revocation, decline/re-invite, member account deletion preserving shared
  dog/photo/health rows, owner deletion removing dogs/files/links, clean logs with
  no emails/tokens/invite links/notes/photo secrets; backend stopped, port 8080
  free, synthetic rows and rate-limit buckets cleaned).
- **Limits / not in this slice:** no leave-household flow (owner removes
  members), no ownership transfer, no per-dog granular sharing or guest/viewer
  role, no family audit log beyond existing account/deletion behavior, no push/
  email notification when membership/role changes, no shared-dog export for
  members and no household data in the JSON export yet; invite acceptance for a
  brand-new user requires registering, confirming email, onboarding and then
  reopening the email link (login supports return-to-invite redirect). Email
  spoofing/ownership is anchored to the verified account email; duplicate pending
  invitations are prevented per owner+email.

### Notifications: preferences, email and Web Push (P1-3)

- **Model:** `V17__notifications.sql` adds `notification_preferences` (one row
  per user with independent `email`/`push` booleans for `REMINDERS`, `LOST_PETS`,
  `MODERATION`, `COMMUNITY`), `push_subscriptions` (per-user browser endpoint,
  `p256dh`/`auth` subscription keys, timestamps; endpoint unique) and
  `push_outbox` (user, subscription, JSON payload, attempts, `next_attempt_at`,
  `created_at`) plus `reminders.last_notified_due_at`.
- **Defaults:** reminders, lost pets and moderation are enabled for email and
  push; community activity is opt-in (off for both channels). Transactional
  emails (verification, household invitation, account deletion) are not governed
  by topic preferences and always go through `email_outbox`.
- **API (all authenticated, authenticated rate-limit rule
  `notification-settings-user` default 60/hour):**
  - `GET /api/v1/notifications/settings` returns
    `{reminders:{email,push}, lostPets:{email,push}, moderation:{email,push},
    community:{email,push}, push:{configured, vapidPublicKey, subscriptions}}`
    with `Cache-Control: no-store`; reading creates the default preference row.
  - `PATCH /api/v1/notifications/preferences` accepts the full four-topic
    `{email,push}` object (all fields required; missing/null fields →
    `400 validation_error`), updates atomically and returns the settings.
  - `POST /api/v1/notifications/push/subscriptions {endpoint,p256dh,auth}`
    validates HTTPS on an allowlisted push-service host, no userinfo/fragment,
    default/dedicated 443, uncompressed P-256 `p256dh` (65 bytes on the curve) and
    16-byte `auth`; invalid input → `400 invalid_push_subscription`. It returns
    `201` for a new subscription or `200` when the same browser endpoint is
    re-registered or transferred from another account (old queued pushes are
    removed on transfer; per-user cap 10 → `409 push_subscription_limit`).
    Responses contain only `{id, createdAt, updatedAt}`, never endpoint/keys.
  - `DELETE /api/v1/notifications/push/subscriptions` with `{endpoint}` removes
    only the caller's matching subscription (idempotent `204`; foreign/unknown
    leaves other users' rows intact); with no/blank endpoint removes all of the
    caller's subscriptions and queued pushes.
  - Without both VAPID keys `push.configured=false`, `vapidPublicKey=null`, and
    `POST` returns `503 push_unavailable`; email preferences keep working.
- **Events and recipients (per-recipient preference check before every channel):**
  - **Reminders:** the scheduled `ReminderNotificationScheduler` scans active
    reminders whose `dueAt <= now` and whose current due occurrence has not been
    marked (`last_notified_due_at` null/older than `dueAt`), locks the reminder
    row, sends to the owner and all household members, then marks
    `last_notified_due_at`; recurring reminders re-arm automatically when the
    next `dueAt` arrives. Scan interval defaults 60 s (initial delay 15 s),
    configurable by `DOG_NOTIFICATIONS_REMINDER_SCAN_INTERVAL_MS` /
    `_INITIAL_DELAY_MS`.
  - **Moderation:** direct approve/reject decisions notify the publication
    author (`MODERATION`) with the publication type, rejection reason/comment
    and a link; appeals notify the appellant on uphold/overturn. Overturning an
    appeal sends the appeal-decision notification and, for lost pets/community
    posts, the city broadcast, without duplicating an "approved" notification.
  - **Lost pets:** approving (or overturning rejection of) a report notifies
    active, verified users whose completed profile city matches the report city,
    excluding the author (`LOST_PETS`: type, pet name, approximate area,
    description excerpt, `/lost-pets` link).
  - **Community:** publishing (or overturning rejection of) a post notifies the
    same city audience excluding the author (`COMMUNITY`; default off, so only
    opted-in users receive it) with a short post excerpt and `/community` link.
  - **Content:** plain-text emails with frontend base
    `DOG_NOTIFICATIONS_FRONTEND_BASE_URL` (default `http://localhost:3000`) and
    links to `/notifications`; push JSON payloads are short
    `{topic,title,body,url,tag}` envelopes (relative in-app `url`), never include
    notes/tokens or secrets, and are stored in `push_outbox` in the same business
    transaction as the triggering change.
- **Web Push transport (no third-party library):** VAPID (RFC 8292) ES256 JWT
  with `Authorization: vapid t=..., k=...`, `aes128gcm` payload encryption
  (RFC 8291/8188: ephemeral P-256 ECDH, HKDF-SHA256, random 16-byte salt,
  AES-128-GCM, single 4096-byte record) implemented with JDK 21 crypto in
  `WebPushCrypto`. Configure with `DOG_PUSH_VAPID_PUBLIC_KEY` (base64url
  65-byte uncompressed public key), `DOG_PUSH_VAPID_PRIVATE_KEY` (base64url
  32-byte private scalar) and `DOG_PUSH_VAPID_SUBJECT` (mailto/https contact;
  replace the placeholder before launch); invalid/mismatched pairs fail startup
  without logging key material. Endpoint hosts are allowlisted by
  `DOG_PUSH_ALLOWED_HOSTS` (defaults: `.push.services.mozilla.com`,
  `fcm.googleapis.com`, `web.push.apple.com`, `.notify.windows.com`) in both API
  validation and the gateway. A scheduled `PushOutboxDispatcher` sends pending
  rows with 5 attempts and exponential backoff from
  `DOG_PUSH_RETRY_BASE_DELAY` (default 1 minute, capped at 1 hour); 404/410 or
  invalid subscription keys delete the subscription and its queued messages.
  Endpoints, keys and payloads are never logged; `WebPushGateway` sends with
  `TTL` from `DOG_PUSH_TTL_SECONDS` (default 3600).
- **Account lifecycle:** deletion removes the user's preferences, push
  subscriptions and queued push rows (explicitly, since accounts are tombstoned
  rather than hard-deleted). JSON export adds `notificationPreferences`
  (defaults when no row exists) and deliberately omits push endpoints/keys.
- **Frontend:** `/notifications` (linked from `/profile` as «Настроить
  уведомления») shows loading/error/retry states, a push-device card (disabled
  explanation when VAPID keys are absent/unsupported/permission denied, connect
  with browser permission + `PushManager.subscribe`, disconnect this device,
  confirmed delete-all, subscription counter) and a four-topic × email/push
  checkbox matrix with dirty/saving/saved/reset/error states and localized
  errors. `public/sw.js` (cache bumped to v2) handles `push` (JSON title/body/
  url/tag with safe relative URLs and generic fallback) and `notificationclick`
  (focus existing same-origin window + navigate or open a new one). Service
  worker registration remains production-only via `ServiceWorkerRegistrar`;
  pressing «Подключить push» in development registers `/sw.js` on demand.
- **Tests/live:** `NotificationsIntegrationTest` (5 Testcontainers Postgres
  tests: dispatcher success/retry/gone/subscription cleanup; settings defaults/
  validation/preferences/subscription lifecycle/transfer/limit/delete-all;
  moderation + lost-pet + community + appeal notifications with city/preference/
  author exclusions; reminder scheduler to owner+member with mixed channels and
  duplicate prevention; export preferences/no secrets + account deletion
  cleanup). `NotificationsPushDisabledIntegrationTest` (VAPID absent →
  `push_unavailable`, email preferences still work). `WebPushGatewayTest` (3
  unit tests: RFC 8291/8188 encryption independently decrypted, VAPID JWT
  signature/claims, HTTP delivery headers, 410/503 classification, allowlist and
  VAPID pair validation). `RateLimitIntegrationTest` adds
  `notification-settings-user`. Full backend `./mvnw -B verify` passed
  **84 tests**. Playwright `tests/notifications.spec.ts` (2 scenarios ×2:
  topic matrix save/reset/error; mocked browser push connect/disconnect/
  delete-all) and full suite passed **90 tests**; lint/typecheck/
  build 0. Live check with real backend + PostgreSQL V17 + MinIO + Mailpit:
  **214 assertions passed** (settings/defaults/validation/VAPID public key,
  subscription validation/transfer/owner scoping, preference matrix, lost-pet
  city broadcast + opt-out, community opt-in + rejection + appeal overturn/
  uphold, reminder scheduler to owner+member with email/push envelopes and
  duplicate prevention, export without push secrets + deletion cleanup, clean
  logs with no PII/tokens/invite links/endpoints/keys/message text; backend
  stopped, port 8080 free, synthetic rows and rate-limit buckets cleaned).
- **Limits / not in this slice:** no automatic SLA escalation notification to
  moderators; no per-device subscription labels or admin push broadcast; no
  digest/quiet hours/retry-after-delivery analytics; city fan-out resolves all
  matching residents in one transaction (needs batching/queue at scale); stale
  subscriptions are cleaned on 404/410 or manual removal, and browser endpoints
  are not revalidated until delivery; push delivery is not attempted against
  live Chrome/Firefox/Apple push services in the local live check (the gateway
  is verified against a local HTTP server in unit tests and the outbox envelope
  is verified live), and production VAPID contact/subject/SMTP provider remain
  operational open items; rate-limit enforcement for notification mutations is
  per-user only (same DB fixed-window mechanism as other write rules).

### Dog photo and public card

- A profile photo is optional. The owner uploads it with `PUT /dogs/{id}/photo`;
  JPEG, PNG and WebP up to 10 MB are accepted after server-side signature
  detection (client MIME type and filename are ignored), antivirus scanning and
  EXIF/GPS metadata stripping before private storage.
- The photo object is stored privately. It is never public in the bucket; access
  uses short-lived signed URLs (5 minutes).
- `publicProfile` is `false` by default. Only the owner can change it via
  `PATCH /dogs/{id}/visibility`.
- Any visitor (including anonymous guests) can read `GET /api/v1/public/dogs/{id}`
  only while the flag is enabled and the owner account is active. The card
  exposes `id`, `name`, `breed`, `sex`, `ageMonths` and the profile `photo`; it
  never exposes notes, exact birth date, owner identity, health records or
  attachments. P1-5 adds the city-scoped `/api/v1/public/dogs` directory and
  `PUBLIC_DOG_CARD` reports (see the P1-5 section below).
- A hidden card, a card of a blocked/deleted owner and a missing dog all return
  `404 dog_not_found`, so the owner or account status cannot be probed through
  different responses. The owner-only `/dogs/{id}` CRUD endpoint still returns
  `404` for everyone else.
- The frontend public card lives at `/dogs/{id}` and opens without login (the
  owner profile has a link to it once visibility is enabled, plus a link to the
  `/dogs` directory); hidden/missing cards show the same generic unavailable
  state. Authenticated visitors can report a public card from the card page;
  guests see a login CTA.
- Replacing or removing a photo deletes the old object from storage. Deleting a
  dog removes its profile photo and all health attachments from storage.

### Health journal, attachments and reminders

- Health event types: `VACCINATION`, `TREATMENT`, `VISIT`, `PROCEDURE`,
  `WEIGHT`, `NOTE`. `eventDate` is required and cannot be in the future; `notes`
  are capped at 2000 characters. `weightKg` is required only for `WEIGHT`
  (0.1–200 kg, up to 2 decimals) and rejected for other types. The journal is a
  private owner record, not a diagnosis or medical advice.
- Health attachments accept JPEG, PNG, WebP or PDF up to 10 MB, validated by
  file signature, antivirus-scanned and metadata-stripped for images before
  storage (PDFs kept byte-for-byte). They are owner-only, private in storage and
  returned through short-lived signed URLs; they are single-use per health
  event. Profile photos use a separate purpose and cannot be attached to health
  events.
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
  no clinic) exist only in the Москва test city (`is_demo=true`,
  `source=DEMO_FIXTURE`, status `USER_SUBMITTED`, no verification date, no
  ratings/reviews/hours/contacts) and are labelled “Демо-место · не проверено”.
  They are not real organizations. The seeder is idempotent and gated by
  `DOG_PLACES_DEMO_FIXTURES`; when disabled it does not seed, and any existing
  demo rows are hidden from both search and detail. Demo fixtures can never be
  moderated into `MODERATOR_VERIFIED`, and reviews on demo places are rejected
  with `400 review_not_allowed`.
- The city API/`City` response includes nullable `centerLat`/`centerLon`; the
  Москва center (`55.751244, 37.618423`) is used only as an explicit fallback
  search anchor. P1-1 implements OpenStreetMap raster tiles and a
  Nominatim-compatible geocoder proxy (configurable provider, attribution,
  caching, throttle); the pre-launch provider/coverage/cost/licence review
  remains open question #2.
- Frontend `/map` shows an interactive Leaflet OpenStreetMap view with anchor
  and place markers next to the list-based PostGIS search and an explicit
  address-search card backed by the geocoder proxy. Exact browser geolocation is requested
  only after clicking "Искать рядом", sent only as search coordinates and never
  saved in the profile; if permission is denied or unavailable, the user can
  search from the city center. `/places/{id}` shows category, status, source,
  last-verified date or "не проводилась", all attributes with their source,
  unknown fields as not specified, and a route action that stays disabled unless
  `NEXT_PUBLIC_ROUTE_URL_TEMPLATE` is configured with `{lat}` and `{lon}`
  placeholders. The route provider is not chosen in code.
- Public GET reads of published places, reviews and categories are allowed
  without login under the P0-5 public-read allowlist and rate limit; all writes
  (suggestions, reviews, reports), own lists and moderation still require a
  bearer token. Reports on published reviews/posts/lost-pet reports are
  implemented in P0-2.

### City directory, owner city change, place suggestions, reviews and moderation

- **Test cities and directory:** the four featured test cities are Москва,
  Санкт-Петербург, Новосибирск and Красноярск. The directory also contains all
  1116 cities of Russia from the open `hflabs/city` list
  (<https://github.com/hflabs/city>, based on the Wikipedia list of cities of
  Russia, CC BY-SA 4.0; accessed 2026-12-22), with normalized region labels,
  coordinates and IANA time zones (stored as reference data in
  `V7__russian_cities.sql`). The data is a reference directory only and makes no
  claim about real places in those cities; the final pilot city/district is
  still open question #1.
- `GET /api/v1/cities` without `q` returns the four featured test cities in order
  (Москва, Санкт-Петербург, Новосибирск, Красноярск). `q` (trimmed, max 80
  chars) searches all cities by name or region with escaped `ILIKE` wildcards;
  `limit` defaults to 20 (range 1..50). Invalid `q`/`limit` returns the unified
  `400 invalid_filter` envelope. Cities are never marked `demo=true` now.
- `PATCH /api/v1/me/city` with `{cityId}` changes the owner's city at any time
  after onboarding (locale and onboarding state are preserved; a missing city
  returns `404 city_not_found`). The profile screen has a searchable “Сменить
  город” flow; onboarding uses the same searchable picker instead of a fixed
  select. Existing reminders keep the time zone captured at creation.
- **Place suggestions:** `POST /api/v1/places/suggestions` requires a completed
  owner profile with a city (otherwise `400 profile_city_required`). Fields:
  `name` (2–160), `categorySlug` (fixed taxonomy), `address` (2–240), `lat`
  (-90..90), `lon` (-180..180), optional `description`/`visitingRules` (≤2000),
  `phone` (≤40), `website` (http/https only, ≤300) and `openingHours` (≤240).
  The place is created in the owner's profile city with
  `source=USER_SUGGESTION`, status `NEEDS_REVIEW` and the suggestion is
  `PENDING`. It is absent from search and detail until approved.
- `GET /api/v1/places/suggestions` returns only the caller's own suggestions
  (`PENDING`, `APPROVED`, `REJECTED`) and never exposes another user's list.
- **Moderation queue and roles:** `app_users.role` is `USER`, `MODERATOR` or
  `ADMIN`; new registrations always get `USER`. Roles are assigned operationally
  (local/dev: SQL update) — there is no self-elevation or role-management API
  yet. `/api/v1/moderation/**` requires `MODERATOR` or `ADMIN` on the server
  (401 anonymous, 403 for regular users). The queue merges pending suggestions,
  reviews, lost-pet reports and community posts oldest first, supports
  `type=PLACE_SUGGESTION|PLACE_REVIEW|LOST_PET_REPORT|COMMUNITY_POST`, `limit`
  (1..50, default 20) and `offset` (0..10000); invalid values return
  `400 invalid_filter`. Responses contain no author/submitter identity or email.
- Approving a suggestion marks the suggestion `APPROVED` and the place
  `MODERATOR_VERIFIED` with `lastVerifiedAt=now`; rejecting marks both `REJECTED`
  and the card stays hidden. Repeating a decision returns `409
  moderation_conflict`. This approval semantics is a technical default, not a
  final verification-policy decision (open question #4).
- **Reviews:** one review per user per place (duplicate → `409
  review_already_exists`); `rating` is an integer 1..5 and `text` is 10–2000
  characters after trimming. Reviews are accepted only for published non-demo
  places (`404 place_not_found` for hidden/missing, `400 review_not_allowed` for
  demo cards). A new review starts as `NEEDS_REVIEW` and is visible only to its
  author via `GET /api/v1/places/{id}/reviews/me`. Public `GET
  /api/v1/places/{id}/reviews` returns only `PUBLISHED` reviews, newest first,
  with `total`, `averageRating` (rounded to one decimal, `null` when none),
  `limit` (default 10, max 50) and `offset` (0..10000). Moderator approval sets
  `PUBLISHED`; rejection sets `REJECTED`. Since P2-11 list/own/create responses
  include the public `author` summary (`username`, display name, signed avatar,
  trusted badge) and never account id/email; hidden/disabled/deleted profiles
  yield `author:null`, and moderation/admin queues stay anonymous.
- **Audit:** every successful moderator decision appends a row to
  `moderation_actions` (`moderator_id`, action code, target type/id, timestamp)
  in the same transaction; no free text or personal data is stored there.
- **Frontend:** `/places/suggest` (form with client/server validation, success
  state and “Мои предложения” statuses), `/places/{id}` (published reviews with
  average, review form, author's own review and status, demo-review disabled
  state), `/moderation` (moderator gate, type filter, queue cards, approve/reject
  actions with error feedback, empty/loading/error states) and `/profile`
  (searchable city change, moderator entry point). Place comments were added in
  P2-6 and moderated place photos in P2-13.

### Lost-pet reports

- **Creation:** `POST /api/v1/lost-pet-reports` requires a completed owner
  profile with a city (`400 profile_city_required`) and creates a report in that
  city with status `NEEDS_REVIEW` (hidden from the feed/detail until approved).
  `reportType` is `LOST` or `FOUND`; `description` is 10–2000 chars and
  `approximateArea` is 2–200 chars (both trimmed). `dogId` is optional and only
  allowed for `LOST`: the dog must belong to the author, otherwise the same
  `404 dog_not_found` is returned as for a missing dog; `FOUND` with `dogId`
  returns `400 validation_error`. When a dog is linked, the stored `petName` is
  taken from that dog; otherwise `petName` is optional (≤80 chars).
- **Approximate zone only:** `approxLat`/`approxLon` are optional but must be
  supplied together and in range. The server rounds both to two decimals
  (roughly a 1 km grid) before saving; exact coordinates are never stored (a
  database check rejects finer precision). The UI rounds geolocation-derived
  coordinates in the browser before sending them. No exact live location is
  requested automatically; geolocation is opt-in per click.
- **Linked dog preview:** a public report linked to the author's dog exposes
  only `name`, `breed`, `sex` and the dog's profile photo through a 5-minute
  signed URL (plus `petName` snapshot). Linking the dog in a report is an
  explicit action and does not enable the dog's public card (`publicProfile`).
  Notes, exact birth date, owner identity, health data and microchip data are
  never exposed. If the dog is later deleted, the report stays with the stored
  `petName` and `dog: null`.
- **Public author summary (P2-11):** public feed/detail and own list/create
  responses include `author {username, displayName, avatarUrl,
  avatarUrlExpiresAt, trustedPublisher}` with no account id/email/phone;
  hidden/disabled/deleted profiles yield `author:null`; the moderation queue
  stays anonymous. This does not expose the report's coarse coordinates or any
  dog privacy fields beyond the existing preview.
- **Lifecycle:** moderator approval sets `ACTIVE` with `publishedAt=now` and
  `expiresAt=publishedAt + doghood.lost-pets.expiry-days` (default 30 days, env
  `DOG_LOST_PETS_EXPIRY_DAYS`, allowed 1..365); rejection sets `REJECTED`. Both
  are recorded in `moderation_actions` as `LOST_PET_APPROVED`/
  `LOST_PET_REJECTED`; repeated decisions return `409 moderation_conflict`. The
  author can close an active, non-expired report with
  `POST /api/v1/lost-pet-reports/{id}/close` (→ `CLOSED`, `closedAt` set; foreign
  or missing reports return the same `404 lost_pet_report_not_found`; other
  states return `409 report_not_active`).
- **One-time extension (P1-4):** `POST /api/v1/lost-pet-reports/{id}/extend`
  (author only) adds `doghood.lost-pets.extension-days` (default 30, env
  `DOG_LOST_PETS_EXTENSION_DAYS`, 1..365) to `expiresAt` while the report is
  `ACTIVE` and not expired, and sets `extendedAt`. It is allowed once:
  a second active extension returns `409 report_already_extended`; pending,
  rejected, closed or effectively expired reports return `409 report_not_active`;
  foreign/missing report returns the same `404 lost_pet_report_not_found`.
  `extendedAt` is included in report responses and the JSON export; extension
  does not re-broadcast a notification.
- **Report photos (P1-4):** `V18__lost_pet_improvements.sql` adds
  `lost_pet_report_photos` (one private photo per report, owner, storage key,
  MIME, size, AV time, `metadata_stripped`, created_at) and widens
  `quarantined_files` with nullable `dog_id` + `lost_pet_report_id` so infected
  report uploads are quarantined without inventing a dog profile.
  `PUT /api/v1/lost-pet-reports/{id}/photo` (multipart `file`) is author-only,
  allowed only while the report is `NEEDS_REVIEW` and has no linked dog profile
  (so `FOUND` reports and `LOST` reports without a profile dog can carry a
  photo; linked-dog reports use the profile photo and return `409
  report_photo_not_allowed`). JPEG/PNG/WebP only (≤10 MB, magic bytes, no trust
  in filename/client MIME); `503 file_scan_unavailable` on scanner outage,
  `422 file_infected` with private quarantine metadata (admin list shows
  `lostPetReportId`, no storage key/URL), `400 empty_file`/`file_too_large`/
  `unsupported_file_type`; sanitized bytes are stored privately with EXIF/GPS/
  comments stripped and length/type validation. Replacing a pending photo stores
  a new object and deletes the old one after commit; `DELETE .../photo` (same
  ownership/state rules, idempotent `204`) removes metadata and object. After
  approval the photo is locked (`409 report_photo_locked`), exposed as a
  short-lived signed URL in public feed/detail and in the author's own list;
  pending/rejected reports never expose it publicly. The moderation queue
  includes the signed photo URL for moderators (`lostPet.photo`), with no author
  identity. Photos are included in account export (`lostPetReportPhotos` with
  signed URL, no storage key); account deletion removes metadata and S3 objects.
- **Reports/closing/nearby notifications:** content complaints about active
  lost-pet publications use the existing P0-2 reports flow
  (`POST /api/v1/reports` with `targetType=LOST_PET_REPORT`) and the feed's
  «Пожаловаться» form; closing after the dog is found remains the author-only
  close action (and is now covered together with extension/photos). Newly
  published reports notify active verified residents of the same city through
  the P1-3 `LOST_PETS` email/Web Push topic (excluding the author, respecting
  opt-out). Radius-based nearby targeting remains open because the product stores
  only a city (not user coordinates): see open question #17.
- **Reads:** `GET /api/v1/lost-pet-reports` returns only `ACTIVE`, non-expired
  reports from the caller's profile city, newest published first, with optional
  `type=LOST|FOUND`, `limit` (default 20, 1..50) and `offset` (0..10000); invalid
  values return `400 invalid_filter`. `GET .../mine` returns the caller's own
  reports with any status. `GET .../{id}` returns `ACTIVE`/`CLOSED` reports and
  expired ones as effective `EXPIRED`; `NEEDS_REVIEW`/`REJECTED`/missing all
  return `404 lost_pet_report_not_found`. Responses never include the author id
  or email.
- **Frontend:** `/lost-pets` shows the local active feed (type filter, load more,
  empty/loading/error states, report photo / linked dog preview, complaint
  form), the owner's reports with honest statuses, a one-time «Продлить на 30
  дней» action on active reports without `extendedAt` (shows `Продлено` date and
  disables after extension), close action after found, and pending-report photo
  controls (upload/replace/delete with file validation, AV/EXIF hints, signed
  image preview and per-card errors). `/lost-pets/new` has the LOST/FOUND form,
  own-dog select for LOST, optional photo upload for FOUND/no-profile reports
  (create-then-upload with a clear fallback if photo upload fails while keeping
  the created report), opt-in geolocation or manual approximate coordinates with
  validation and a moderation-pending success state. `/community` links to the
  board, and the home screen has a lost-pets entry. `/moderation` lost-pet cards
  show the signed report photo when present; `/admin` quarantine shows either
  the dog profile or lost-pet report id for each quarantined file.
- **Tests/live (P1-4):** `LostPetImprovementsIntegrationTest` (3 Testcontainers
  Postgres+MinIO tests with a stub scanner: extension once/foreign/pending/
  expired/closed + complaint + close after found + export `extendedAt`; pending
  found-report photo upload with EXIF strip, private signed URL, moderation
  queue photo, PNG replacement removing old object, publication lock, linked-dog
  409, delete, export signed link without storage key, account deletion cleanup;
  infected photo quarantine fail-closed/outage, admin metadata list with
  `lostPetReportId` and purge). Existing lost-pet/account/file-security/admin
  suites remain green. Playwright `tests/lost-pets-improvements.spec.ts` (2
  scenarios ×2: extend + pending photo upload/replace/delete; create found report
  with photo + upload failure fallback) and full suite **94 tests**;
  lint/typecheck/build 0. Live check (real backend + PostgreSQL V18 + MinIO +
  ClamAV + Mailpit) passed **127 assertions** (one-time +30-day extension/
  conflicts/export, complaint on active lost pet, close after found; clean
  found-report photo through real ClamAV with EXIF/GPS strip + signed download,
  moderation queue photo, PNG replace removing old object, publication lock,
  linked-dog 409, delete, export signed link, account deletion removing metadata/
  S3 objects; real ClamAV container stopped → `503 file_scan_unavailable` with no
  stored row, restarted → clean upload/approval; clean logs with no PII/tokens/
  filenames/EXIF/storage/quarantine keys; backend stopped, port 8080 free,
  synthetic rows and rate-limit buckets cleaned). Infected report-photo
  quarantine + admin `lostPetReportId` list/purge is verified by the integration
  test with a stub scanner; real ClamAV in this container did not flag EICAR
  inside JPEG bytes, so live focused on fail-closed outage + clean scan.
- **Limits / not in this slice:** report photo upload/replace/delete is allowed
  only while pending (editing published reports/photos is not supported); there
  is no report edit or renewal beyond one +30-day extension; nearby alerts are
  city-local via P1-3 because no user coordinates are stored (radius/frequency
  remain open question #17); content reports remain post-publication complaint
  handling (no takedown workflow beyond existing moderation); human media
  moderation of photos is not a separate queue (automated AV/EXIF checks +
  moderator sees the photo in the report queue).

### Public dog card discovery, reports and anti-scraping (P1-5)

- **Schema:** `V19__public_dog_cards.sql` extends
  `content_reports_target_type_allowed` with `PUBLIC_DOG_CARD`, adds
  `owner_profiles_city_idx` for city-scoped discovery and a partial index
  `dogs_public_profile_owner_idx` for opt-in cards.
- **Directory and search:** `GET /api/v1/public/dogs` returns
  `{items,total,limit,offset}` with the same safe card shape as the direct card
  (`id`, `name`, `breed`, `sex`, `ageMonths`, signed profile `photo`, plus the
  P2-11 public `author` summary: username/display name/avatar/trusted badge,
  null for a hidden/disabled/deleted profile) and never owner account
  ids/emails, notes, birth dates or storage keys. Guests must pass
  `cityId`; authenticated callers without `cityId` fall back to their completed
  profile city; malformed/unknown city, invalid sex or bad limits return
  `400 invalid_filter` without echoing rejected input, and missing city returns
  `400 city_required`. Only dogs with `publicProfile=true` whose owner is
  enabled, non-deleted and has completed onboarding in the requested city are
  listed; there is no nationwide listing. `q` is trimmed, capped at 80 chars and
  escaped `ILIKE` over name/breed only; `sex` is `MALE`/`FEMALE`/`UNKNOWN`;
  `limit` defaults to 20 (1..50) and `offset` is 0..10000; ordering is name then
  id for stable paging. Withdrawing consent (`PATCH /dogs/{id}/visibility`) or
  blocking/deleting the owner removes the card from directory and direct link
  immediately; private, blocked-owner and unknown direct-card ids all return the
  same `404 dog_not_found`.
- **Reports on public cards:** authenticated users submit
  `POST /api/v1/reports` with `targetType: "PUBLIC_DOG_CARD"` through
  `ReportForm` on `/dogs/{id}`. Only a currently public card is reportable
  (`404 report_target_not_found` for hidden/private/unknown), owners cannot
  report their own card (`400 report_own_content`), and a second report by the
  same user returns `409 report_already_exists`. The shared ADMIN queue exposes
  the target as «Публичная карточка собаки» with preview `name · breed` and the
  owner/reporter emails for moderation; dog notes stay hidden. Resolution uses
  the existing resolve/dismiss flow and does not automatically unpublish a card
  (moderation/takedown policy remains open question #4).
- **Anti-scraping:** in addition to `public-read`, the public-read interceptor
  enforces dedicated fixed-window buckets `public-dog-search` (default 30/min on
  the directory) and `public-dog-card` (default 60/min on direct cards), per
  anonymous socket IP or authenticated user, with hashed identifiers in the same
  `rate_limit_buckets`. Exceeding either returns `429 rate_limited` with
  `Retry-After`/`X-RateLimit-*`. Combined with city scoping, capped paging,
  immediate opt-out/block hiding and no owner/contact fields, this is the
  baseline anti-scraping design; CAPTCHA/edge WAF/CDN bot rules and public-read
  caching remain operational follow-ups.
- **Frontend:** `/dogs` is the public opt-in directory: guests choose a city via
  `PublicCityChooser`, authenticated users use their profile city, and the page
  offers explicit-submit search by name/breed, a sex filter, reset, summary
  «Найдено карточек…», loading/error/empty/load-more states and cards linking to
  `/dogs/{id}`; tiles show the P2-11 `AuthorLink` or neutral fallback.
  `/dogs/{id}` shows the public card with `AuthorLink` (owner public profile)
  plus «Жалоба на карточку»
  (`ReportForm` for authenticated users; «Войти, чтобы пожаловаться» for
  guests). The home screen has a «Публичные карточки» entry, the owner dog page
  links to the directory and reflects the public-card semantics in its hint,
  and `/admin` labels `PUBLIC_DOG_CARD` reports in the shared queue.
- **Tests/live (P1-5):** `PublicDogCardsIntegrationTest` (2 Testcontainers
  Postgres tests: city-scoped opt-in directory, escaped name/breed search, sex
  and paging, guest/auth city validation, blocked-owner exclusion, private
  hiding, immediate opt-out/opt-in and direct-card 404s; report creation,
  duplicate/own/hidden/unknown guards, ADMIN queue preview/title and
  resolve/conflict). `RateLimitIntegrationTest` adds
  `publicDogDirectoryAndCardHaveDedicatedAntiScrapingBuckets`. Full backend
  `./mvnw -B verify` passed **90 tests**. Playwright `tests/public-dogs.spec.ts`
  (3 scenarios ×2: guest city/search/sex/reset/detail; 429 retry + load-more;
  signed-in home entry + report error/success) plus an admin-queue test in
  `tests/admin.spec.ts`; full suite **102 tests** (mobile + desktop);
  lint/typecheck/build 0. Live check against real backend + PostgreSQL V19 +
  Mailpit + MinIO passed **163 assertions**: V19 constraint/indexes, directory
  across three cities with guest/auth buckets and 429/Retry-After on search and
  card, blocked/private exclusions, immediate opt-out/opt-in, report
  lifecycle/admin preview/resolve without notes, hashed-only buckets, clean logs
  with no emails/tokens/notes/comment/PEPPER, synthetic rows cleaned; backend
  stopped, port 8080 free.
- **Limits / not in this slice:** no nationwide or cross-city listing, no
  full-text/fuzzy search, ranking or geolocation-radius search; no public
  directory for un-onboarded owners; no CAPTCHA/spam scoring/edge WAF or public
  read caching; no automatic takedown or owner notification when a card is
  reported (admins resolve reports manually); P2-2 cross-section blocks hide
  community posts, lost pets, place reviews and public dog cards (and related
  notifications) mutually for authenticated users while guests remain unaffected;
  public card data remains limited to the opt-in safe fields and is not editable
  by visitors.

### Community feed (chosen MVP social scenario)

- **Chosen scenario (#3):** local groups/feed. Slice 8 implements it as one
  city-local text feed (the profile city acts as the local community); separate
  group entities/joining, comments, reactions, media attachments, messaging and
  author display names are not part of this MVP slice.
- `POST /api/v1/community/posts` requires a completed profile city
  (`400 profile_city_required`), trims `body` and validates 10–2000 characters
  (`400 validation_error`), and stores the post with status `NEEDS_REVIEW` in the
  author's city. Pending posts are hidden from the feed but visible in the
  author's own list. Responses never include the author id or email.
- `GET /api/v1/community/posts?limit=&offset=` returns only `PUBLISHED` posts of
  the caller's profile city, newest publication first (`publishedAt DESC, id
  DESC`); `limit` defaults to 20 (1..50), `offset` is 0..10000, invalid paging
  returns `400 invalid_filter`. `GET .../mine` returns the caller's own posts
  with any status and no pagination. There is no single-post endpoint and no
  editing.
- `DELETE /api/v1/community/posts/{id}` is author-only and works for any status;
  a missing post, another author's post and an already deleted post all return
  the same `404 post_not_found`. Deletion also removes the post from the active
  feed and from the moderation queue (a moderator decision afterwards returns
  `404 post_not_found`).
- **Moderation:** the shared queue accepts `type=COMMUNITY_POST`; items expose
  `communityPost {postId, body, cityName}` and no author identity. Approval sets
  `PUBLISHED` with `publishedAt=moderatedAt=now`; rejection sets `REJECTED`.
  Repeating a decision returns `409 moderation_conflict`. Actions are appended to
  `moderation_actions` as `COMMUNITY_POST_PUBLISHED`/`COMMUNITY_POST_REJECTED`.
- **Frontend:** `/community` is now the city feed with load-more, loading/error/
  empty states, “Мои публикации” with statuses and delete, plus the “Потеряшки”
  entry; `/community/new` is the text-post form with validation, server-error
  retry and a moderation-pending success state. `/moderation` includes community
  posts in the type filter and a post card with approve/reject actions.
- **Still not implemented in slice 8 (later P2):** separate groups/join flows,
  reactions, media/uploads, private messages, post editing and author display
  names/avatars (comments were added later in P2-4). Reports (P0-2), notifications (P1-3), abuse rate limits (P0-5)
  and user-level blocking across community/lost-pet/review/dog surfaces
  (P2-1/P2-2) were added in later slices. Until
  display names exist, posts use the neutral label “Пользователь Doghood” and
  never reveal email addresses.

### User-level blocking in the community feed (P2-1)

- **Schema:** `V20__user_blocks.sql` adds `user_blocks` (`id`, `blocker_id`,
  `blocked_id`, `target_type`, `target_id`, `created_at`; checks
  `blocker_id <> blocked_id` and `target_type IN ('COMMUNITY_POST')`; unique
  index on `(blocker_id, blocked_id)` plus blocker/blocked indexes). Both user
  FKs cascade on hard delete; account erasure removes rows explicitly because
  account deletion uses tombstones.
- **API:** `POST /api/v1/blocks` with
  `{targetType:"COMMUNITY_POST", targetId}` resolves the author of a currently
  published post and creates a block (`201 {id,targetType,createdAt}`). A
  pending/deleted/unknown post returns `404 block_target_not_found`, blocking
  your own post `400 block_own_content`, a repeated block of the same author
  `409 block_already_exists`; invalid enum/missing fields return the unified
  `400 invalid_request`/`validation_error`. `GET /api/v1/blocks` lists only the
  caller's blocks newest first; `DELETE /api/v1/blocks/{id}` is owner-only
  (`404 block_not_found` for foreign/missing). Responses, lists and export
  never include the blocked user's id/email or the source post id, and no
  notification is sent to the blocked user. Blocking is rate-limited by
  `block-user` (default 30/h per user, `DOG_RATE_LIMIT_BLOCK_USER_LIMIT/_WINDOW`);
  unblocking is not rate-limited.
- **Visibility and notifications:** blocks are mutual for the city feed: a
  viewer's feed excludes posts authored by users they blocked or who blocked
  them, with `total` and pagination computed over the filtered set; `GET
  /community/posts/mine` still shows own posts, moderation/admin queues are
  unchanged and guests/C unaffected. Newly approved posts of a blocked author
  remain hidden. P1-3 community post notifications (email/push) exclude
  recipients with a block relationship to the author in either direction;
  lost-pet notifications are not affected in this slice.
- **Export/erasure:** JSON export adds `blockedAuthors: [{id, targetType,
  createdAt}]` (own blocks only, no third-party identifiers); account deletion
  removes blocks where the account is blocker or blocked.
- **Frontend:** each published post card in `/community` (for authenticated
  viewers, except own posts) shows «Заблокировать автора» next to
  «Пожаловаться» with an inline confirmation/error/loading state; success shows a
  notice and reloads the feed from the server. `/blocks` (linked from `/profile`
  as «Открыть блокировки») lists blocked authors with source label/date,
  unblock with per-row error/success, loading/error/retry and empty states;
  guests see a login CTA. Errors are localized: `block_target_not_found`,
  `block_own_content`, `block_already_exists`, `block_not_found`.
- **Tests/live (P2-1):** `UserBlockIntegrationTest` (Testcontainers Postgres:
  validation, duplicate/own/pending/unknown guards, mutual feed hiding for all
  posts including later-approved ones, filtered pagination, identity-free
  responses/list, own-only unblock/delete, export `blockedAuthors`, unblock
  restore, account erasure both directions). `RateLimitIntegrationTest` adds
  `userBlocksAreRateLimitedPerBlocker`; `NotificationsIntegrationTest` adds
  `communityNotificationsSkipBlockedAuthorsInBothDirections`. Full backend
  `./mvnw -B verify` passed **93 tests**. Playwright `tests/blocks.spec.ts`
  (2 scenarios ×2: inline confirm/cancel/500 retry/feed reload; guest `/blocks`,
  load error/retry, unblock error/success, empty state) and full suite
  **106 tests** (mobile + desktop); lint/typecheck/build 0. Live check against
  real backend + PostgreSQL V20 + Mailpit/MinIO passed **154 assertions**:
  V20 table/checks/indexes, validation/auth guards, mutual feed hiding + filtered
  pagination, later-approved post hidden, notification exclusion both
  directions, duplicate/rate-limit 429 with `Retry-After`, identity-free list,
  foreign unblock guard, export safety, unblock restore + notification resumed,
  block removal on account deletion, hashed-only buckets, clean logs with no
  emails/tokens/post markers/PEPPER, synthetic rows cleaned; backend stopped,
  port 8080 free.
- **Limits / not in this slice (P2-1):** originally blocking applied only to the
  city community feed (posts and community post notifications) and did not
  affect lost-pet reports, place reviews or public dog cards; **P2-2 extends
  blocking to those surfaces** (see the P2-2 section below). Still no author
  display names/profiles, so the block list uses neutral source labels with
  dates; no admin/support-visible block journal; no auto-block from a report; no
  user-level blocking of guest-visible public content.

### Cross-section user-level blocking (P2-2)

- **Schema:** `V21__cross_section_blocking.sql` extends
  `user_blocks_target_type_allowed` with `LOST_PET_REPORT`, `PLACE_REVIEW` and
  `PUBLIC_DOG_CARD` alongside `COMMUNITY_POST`; the same `(blocker_id,
  blocked_id)` pair remains globally unique, so blocking an author from any
  supported surface blocks that author everywhere.
- **Target resolution/validation:** `POST /api/v1/blocks` now resolves authors
  through existing content-module ports (`BlockTargetInfo`):
  - `COMMUNITY_POST` — currently published community post;
  - `LOST_PET_REPORT` — currently publicly readable lost-pet report (active,
    closed or expired; pending/rejected hidden);
  - `PLACE_REVIEW` — published place review;
  - `PUBLIC_DOG_CARD` — currently public opt-in dog card of an active owner.
  Pending/private/hidden/unknown targets return `404 block_target_not_found`;
  own content across all four types returns `400 block_own_content`; repeated
  blocks return `409 block_already_exists`; unknown enum values return
  `400 invalid_request`. `GET /api/v1/blocks` now lists the corresponding safe
  `targetType` labels (`COMMUNITY_POST`, `LOST_PET_REPORT`, `PLACE_REVIEW`,
  `PUBLIC_DOG_CARD`); no author/post identity is exposed.
- **Mutual visibility:** for authenticated viewers, blocks hide both directions
  across:
  - city lost-pet feed (`total`/pagination computed over visible reports) and
    direct `GET /lost-pet-reports/{id}` (`404 lost_pet_report_not_found`);
  - place review list on `GET /places/{id}/reviews` (visible `total` and
    `averageRating` recomputed over visible reviews; blocked author's review
    omitted);
  - public dog card directory `GET /api/v1/public/dogs` (native SQL excludes
    block relationships in both directions; `total` filtered) and direct
    `GET /api/v1/public/dogs/{id}` (`404 dog_not_found`);
  - community feed (P2-1) and community/lost-pet published notifications
    (P1-3): email/push recipients related to the author by a block are excluded
    in both directions.
  Guests, unrelated users, own lists (`/community/posts/mine`,
  `/lost-pet-reports/mine`, `/reviews/me`) and moderation/admin queues are
  unchanged. Unblocking restores visibility immediately; blocks persist across
  source post deletion and are removed on account erasure both ways.
- **Export:** unchanged shape — `blockedAuthors: [{id, targetType, createdAt}]`
  now includes cross-section target types without third-party identifiers.
- **Frontend:** `BlockAuthorAction` generalised by `targetType` with tailored
  confirm/success text and added to `/lost-pets` feed cards, review cards on
  `/places/{id}` (reviews reload with updated total/average) and `/dogs/{id}`
  (after blocking, the card shows a «Карточка скрыта» state with a catalog link).
  `/blocks` shows labels «Автор публикации в сообществе», «Автор объявления о
  потеряшке», «Автор отзыва о месте», «Владелец публичной карточки собаки» and
  updated cross-section copy; profile hint updated accordingly. Guests still
  see no block controls; own content never shows «Заблокировать автора».
- **Tests/live (P2-2):** `UserBlockIntegrationTest` adds
  `crossSectionBlockingHidesLostPetsReviewsPublicCardsAndCommunityMutually`
  (validation for all target types, block via dog card / lost-pet report /
  review, mutual hiding across all four surfaces, review totals/averages,
  guest/C unaffected, unblock restore, filtered pagination).
  `NotificationsIntegrationTest` adds
  `lostPetNotificationsSkipBlockedAuthorsInBothDirections`. Full backend
  `./mvnw -B verify` passed **95 tests**. Playwright
  `tests/cross-blocking.spec.ts` (4 scenarios ×2: lost-pet author block + feed
  reload; place review block + reload; public dog card owner block + hidden
  state; `/blocks` labels for all four types) and full suite **114 tests**
  (mobile + desktop); lint/typecheck/build 0. Live check against real backend +
  PostgreSQL V21 + Mailpit/MinIO passed **192 assertions**: V21 constraint,
  validation for every target type, baseline visibility, block via dog card
  hiding lost pets/reviews/dog directory/direct links with review averages
  recomputed, lost-pet notification exclusion both ways, export safety,
  foreign unblock guard, unblock restore + notification resumed, re-block via
  lost-pet report and place review hiding all surfaces, hashed-only buckets,
  clean logs with no emails/tokens/markers/PEPPER, synthetic rows cleaned;
  backend stopped, port 8080 free.
- **Limits / not in this slice:** blocks do not hide admin/moderation views,
  do not create a block journal or reason, and do not affect guest-visible
  content (no viewer identity); block lists remain neutral (public author links
  were added later in P2-9/P2-11);
  at the time of P2-1/P2-2, comments/reactions/photos/author profiles and place
  photos/comments remained P2 (community comments, reactions, post photos and
  place comments were added later in P2-4, P2-5, P2-8 and P2-6).
  User-level blocking is per-author globally across the supported content
  types, not per-content-type scoped.

### Trusted publishers and phone verification (P2-3)

- **Product change:** pre-moderation remains the default for regular users, but
  users with the **trusted publisher** flag (`Доверенный автор`) publish
  community posts, lost-pet reports, place reviews and place suggestions
  immediately without moderator decisions. Comments on community posts follow
  the same rule since P2-4 (see the comments section below). For `USER`
  accounts trust is a separate boolean flag; `MODERATOR` and `ADMIN` roles
  automatically carry the effective flag (`trustedSource=ROLE`, derived at
  read, not stored in `trusted_publisher`/`trusted_source`). Promotion to
  `MODERATOR` enables it immediately, demotion removes it unless the account
  also has persisted manual/phone-email trust, and manual grant/revoke is
  rejected for role-trusted accounts (`409 admin_conflict`).
- **Schema:** `V22__trusted_publishers.sql` adds `app_users.phone_e164`,
  `phone_verified_at`, `trusted_publisher`, `trusted_source`
  (`MANUAL`/`PHONE_EMAIL`), `trusted_at`, `trusted_by` with format/state checks
  and a unique partial index on verified phones; adds
  `phone_verification_codes` (HMAC-SHA256 code hash, TTL, attempts, used_at);
  adds `auto_published` to `community_posts`, `lost_pet_reports`,
  `place_reviews` and `place_suggestions` and relaxes their moderation-state
  checks so auto-published trusted rows have `moderated_by/at = NULL`; extends
  `moderation_actions` actions with `USER_TRUST_GRANTED`/`USER_TRUST_REVOKED`.
- **Phone verification (test mode, P2-3; now replaced for users by Telegram in
  P2-7):** `POST /api/v1/me/phone/request` normalizes
  Russian `8`/`7`/local and E.164 numbers to `+7...` / `+...`, rejects invalid
  numbers (`400 invalid_phone`) and phones verified by another account
  (`409 phone_already_used`), enforces `phone-code-user` and `phone-code-phone`
  (5/h each) and stores only a keyed hash (pepper
  `DOG_PHONE_CODE_PEPPER`) with 10-minute TTL (`DOG_PHONE_CODE_TTL`), max 5
  attempts and single active code per user. Because no SMS provider is chosen
  yet, the 6-digit code is delivered through the transactional email outbox to
  the account email (Mailpit locally) with a note that this is test mode;
  `POST /api/v1/me/phone/verify` verifies the code, stores the verified phone
  and auto-grants trusted status (`PHONE_EMAIL`) when email is already verified.
  No code is stored in plaintext or logged. Since P2-7 this email-code mode is
  disabled by default (`503 phone_test_mode_disabled`) and the production UI
  confirms phones via the free Telegram bot (see P2-7); a real SMS gateway
  fallback for users without Telegram is an
  open pre-launch item.
- **Admin grant/revoke:** `PATCH /api/v1/admin/users/{id}/trust {trusted}` is
  ADMIN-only. Manual grant works without a verified phone (`source=MANUAL`,
  `trustedBy=admin`). Revoke works even when email and phone stay verified
  (`trustedPublisher=false`, phone/email verification retained) and is audited
  with `previous=<source>`. Automatic grant only happens during verification
  events, so an admin-revoked user stays untrusted until manually re-granted or
  a new phone verification succeeds. `/api/v1/admin/users` now exposes
  `phoneVerified`, `trustedPublisher`, `trustedSource`, `trustedAt`; `/admin`
  users tab shows badges/facts and «Выдать доверенного»/«Отозвать доверенного».
  For `MODERATOR`/`ADMIN` rows the API returns `trustedPublisher=true`,
  `trustedSource=ROLE`, `trustedAt=null`; the `/admin` card shows
  «автоматически по роли» and replaces the manual control with a disabled
  «Доверенный по роли» button. `GET /api/v1/me`, phone/Telegram responses,
  public profiles/author summaries, account export and admin user lists all use
  the same effective flag; existing DB columns are untouched.
- **Automatic publication:**
  - community post → `PUBLISHED` (`publishedAt=now`, `autoPublished=true`, no
    moderator), appears in city feed, community notification sent;
  - lost-pet report → `ACTIVE` (`publishedAt=now`, `expiresAt=now+expiryDays`,
    `autoPublished=true`), appears in active feed, city lost-pet notification
    sent; trusted auto-published active reports may still upload/replace/delete
    the optional report photo (same AV/EXIF pipeline, allowed while ACTIVE with
    `autoPublished=true`; regular reports remain locked after approval);
  - place review → `PUBLISHED` (`autoPublished=true`, no moderator), included
    immediately in public review list/average;
  - place suggestion → suggestion `APPROVED` (`autoPublished=true`, no
    moderator), place created with `verificationStatus=USER_SUBMITTED` and
    `lastVerifiedAt=NULL` (honest user-submitted publication, **never**
    `MODERATOR_VERIFIED` without a moderator); visible in search/detail;
    admin publications list uses `coalesce(moderated_at, created_at)` for the
    published date.
  Rate limits, input validation, blocking and reporting still apply; only
  untrusted pending items enter the moderation queue. Trusted auto-publications
  do not emit "Публикация одобрена" moderation notifications.
- **Export/erasure:** JSON export `account` includes own `phone`,
  `phoneVerified`, `trustedPublisher`, `trustedSource`, `trustedAt`; account
  erasure deletes `phone_verification_codes` and tombstoning clears phone and
  trust fields.
- **Frontend (as landed in P2-3; phone UI replaced by Telegram in P2-7):**
  `/profile` has «Телефон и доверенный автор» (trusted badge/hint,
  initially a request-code/verify/resend email test-mode form with localized
  errors and `refreshProfile` after verification; since P2-7 it uses the
  Telegram-bot deep link + polling flow). Trusted users see «Доверенный автор»
  intros/buttons and instant-publication success states on `/community/new`,
  `/lost-pets/new`, `/places/suggest` (with place link) and review submission
  on `/places/{id}`; own trusted active lost-pet reports can manage photos in
  «Мои объявления». `/admin` users tab shows phone/trust facts and grant/revoke
  controls; audit labels cover `USER_TRUST_GRANTED`/`USER_TRUST_REVOKED`.
- **Tests/live (P2-3):** `TrustedPublisherIntegrationTest` (2 Testcontainers
  tests: phone normalization/hash/attempts/auto-trust, duplicate phone, admin
  manual grant/revoke with verified phone, audit, export/erasure; trusted
  instant publication across community/lost pets/place/review vs untrusted
  moderation queue). `RateLimitIntegrationTest` adds
  `phoneCodeRequestsAreRateLimitedPerUserAndPhone`. Full backend
  `./mvnw -B verify` passed **98 tests**. Playwright
  `tests/trusted-publishers.spec.ts` (3 scenarios ×2: profile phone
  request/wrong code/success auto-trust; admin manual grant + revoke with
  verified phone; trusted community post instant success state) and full suite
  **120 tests** (mobile + desktop); lint/typecheck/build 0. Live check against
  real backend + PostgreSQL V22 + Mailpit/MinIO passed **130 assertions**: V22
  schema/constraints/indexes, phone normalization/code hash/wrong attempt
  persisted/verify/auto-trust, duplicate phone guard, admin manual grant/revoke
  with audit + export + erasure cleanup, trusted instant posts/lost pet/review/
  place with notifications and queue exclusion, place shown as USER_SUBMITTED
  not MODERATOR_VERIFIED, revoked phone-verified + regular users pre-moderated,
  hashed-only buckets, clean logs with no emails/tokens/phone/code/markers/
  peppers, synthetic rows cleaned; backend stopped, port 8080 free.
- **Limits / not in this slice:** at P2-3 phone verification used test
  email-outbox delivery (since P2-7 the UI uses the free Telegram bot and that
  test mode is disabled by default; an SMS fallback is still open);
  `/profile` exposes verify flow but no
  explicit change-verified-phone UI (re-verification via API replaces phone);
  comments on community posts were added later in P2-4; trust is global for all
  supported content types (no per-type scope); auto-published places are user-submitted, not
  moderator-verified; trusted auto-published content has no moderation-audit
  action (only `auto_published=true` for traceability); production SMS
  provider/credentials/sender name and abuse policy for phone verification
  remain open.

### Community comments (P2-4)

- **Scope:** top-level comments on **published community posts** only (no
  replies/threading, editing, reactions, photos or place comments). Reading
  published comments is public (guest-visible; for authenticated viewers authors
  blocked in either direction are excluded mutually before totals/paging).
  Creating a comment requires login and a completed city profile
  (`400 profile_city_required`); commenting on a missing, pending or rejected
  post returns `404 post_not_found`.
- **Schema:** `V23__community_comments.sql` adds `community_comments` (post FK
  with `ON DELETE CASCADE`, author FK, body 1..1000 trimmed chars,
  `NEEDS_REVIEW`/`PUBLISHED`/`REJECTED` state with moderation/auto-publish
  checks, `published_at`, `moderated_by/at`, rejection reason/comment,
  `auto_published`, list/queue/author indexes) and extends the
  `moderation_actions` action/target checks (`COMMUNITY_COMMENT_PUBLISHED`,
  `COMMUNITY_COMMENT_REJECTED`, `COMMUNITY_COMMENT_APPEAL_UPHELD`,
  `COMMUNITY_COMMENT_APPEAL_OVERTURNED`), `moderation_appeals`,
  `content_reports` and `user_blocks` target checks with `COMMUNITY_COMMENT`.
- **API:** `POST /api/v1/community/posts/{postId}/comments {body}` (rate limit
  `community-comment-user`, default 30/h) returns `201` with the comment in
  `NEEDS_REVIEW` for regular users or immediately `PUBLISHED` with
  `autoPublished=true` (no moderator) for trusted publishers.
  `GET /api/v1/community/posts/{postId}/comments?limit=&offset=` returns
  published comments oldest first (`total`, `limit` 20 default/1..50, `offset`
  0..10000, invalid paging `400 invalid_filter`). `GET
  /api/v1/community/comments/mine` lists the caller's own comments in any status
  with rejection reason/comment; `DELETE /api/v1/community/comments/{id}` is
  author-only (`204`, foreign/missing `404 comment_not_found`) and hard-deletes
  the comment. Responses expose a public `author` summary (P2-9) and ordered
  signed `photos` (P2-10) but never author id/email or storage keys.
- **Moderation/appeals:** pending comments join the shared queue as
  `COMMUNITY_COMMENT` with `communityComment {commentId, postId, postPreview,
  body, photos}` (photos previewed since P2-10); `POST /api/v1/moderation/community-comments/{id}/approve|reject`
  publish or reject with the same rejection vocabulary and audit actions;
  repeat decision `409 moderation_conflict`. Rejected comments use the same
  14-day single appeal flow (`POST /api/v1/appeals` with
  `targetType=COMMUNITY_COMMENT`); admin uphold/overturn works and overturn
  publishes the comment. Admin publications filter/overview and report/appeal
  queues include comments. Trusted auto-published comments are excluded from
  the queue and do not emit moderation-approved notifications.
- **Notifications:** when a comment becomes published (trusted immediately,
  moderator approval or successful appeal) the **post author** gets an opt-in
  `COMMUNITY` notification with the comment excerpt and no author identity;
  self-comments on own posts and blocked pairs (either direction) produce no
  notification. Comment authors keep regular P1-3 moderation-decision/appeal
  notifications.
- **Reports/blocks:** `POST /api/v1/reports` accepts `COMMUNITY_COMMENT` for
  published comments on published posts (own content `400 report_own_content`,
  pending/hidden/missing `404 report_target_not_found`, duplicate
  `409 report_already_exists`); admin reports show «Комментарий сообщества»,
  body preview and author email. `POST /api/v1/blocks` accepts
  `COMMUNITY_COMMENT` for published comments (own `400 block_own_content`,
  pending/hidden/missing `404 block_target_not_found`); blocks stay mutual and
  hide comment authors in comment lists as well as the existing four surfaces.
- **Export/erasure:** JSON export adds `communityComments` with own comment
  status/timestamps/rejection fields/`autoPublished` and
  `communityCommentPhotos` (P2-10) with temporary signed links and no keys or
  filenames; blocks list includes `COMMUNITY_COMMENT`. Erasure deletes the user's
  comments, comment photos and comment quarantine rows/objects (and blocks on
  both sides); comments and their photos/quarantine cascade with a deleted post.
- **Frontend:** `/community` post cards have a «Комментарии» toggle with lazy
  loading, empty/loading/error/retry states, oldest-first list, neutral author
  label, pagination, inline form (trusted hint/notice or moderation-pending
  notice, validation, disabled/submit/error states), guest login hint,
  «Пожаловаться» and «Заблокировать автора» on others' comments, and own
  comment marker. «Мои комментарии» shows statuses, pending/published hints,
  rejection reason + appeal form and delete. `/moderation` has a comment type
  filter and comment cards with post preview/approve/reject; `/admin`
  publications filter, reports/appeals labels and audit labels cover comments.
- **Tests/live (P2-4):** `CommunityCommentsIntegrationTest` (2 Testcontainers
  tests: trusted/untrusted comment moderation + queue/approve/reject/appeal
  overturn/audit/notifications/delete/pagination/admin publications;
  blocking/reporting/export/erasure) and
  `RateLimitIntegrationTest.communityCommentsAreRateLimitedPerUser`. Full
  backend `./mvnw -B verify` passed **101 tests** (3:58). Playwright
  `tests/comments.spec.ts` (3 scenarios ×2: regular comment moderation/error/
  delete, trusted instant publication + blocking a commenter, moderator
  approve/reject from queue) and full suite **126 tests** (mobile + desktop);
  lint/typecheck/build 0. Live check against real backend + PostgreSQL V23 +
  Mailpit/MinIO passed **165 assertions**: V23 schema/constraints/indexes,
  pending/missing post guards, validation/onboarding/auth guards, regular
  comment pending vs trusted immediate publication, queue view + exclusion,
  approve/reject/appeal overturn with notifications and audit actions, admin
  publications, comment blocks (mutual hiding/guest unaffected), reports
  (admin preview/resolve), own delete, export, erasure cleanup, hashed-only
  buckets, clean logs with no emails/tokens/markers/peppers, synthetic rows
  cleaned; backend stopped, port 8080 free.
- **Limits / not in this slice:** comments only on community posts (place
  comments remain a separate future flow); no replies/threading/editing, image
  alt-text/order controls or per-photo reports (reports/blocks target the whole
  comment; reactions exist since P2-5 and up to 2 photos since P2-10); no direct
  post/comment permalinks or comment counts in the feed; no guest commenting; no
  automatic takedown after a resolved report (admin decisions stay manual); no
  comment notification to community subscribers, only the post author; hard
  delete by author without an undo; no notification to the post author about
  comments on other people's threads; rate limit tuning for high-activity
  threads remains open.

### Community reactions (P2-5)

- **Scope:** two fixed reaction types — `SUPPORT` («Поддержать») and `PAW`
  («Лапа») — on **published community posts** and **published comments of
  published posts** only. One reaction per user per target; setting the same
  reaction again is a no-op, setting the other reaction switches it, removing
  is idempotent. Reactions are lightweight: no pre-moderation, no audit action,
  no notifications/emails, no reports/blocks on reactions and no admin UI;
  trusted status does not change reaction behaviour.
- **Schema:** `V24__community_reactions.sql` adds `community_reactions` (`id`,
  `user_id` FK with `ON DELETE CASCADE`, polymorphic `target_type`
  `COMMUNITY_POST`/`COMMUNITY_COMMENT`, `target_id`, `reaction`
  `SUPPORT`/`PAW`, `created_at`, `updated_at`, CHECK constraints and unique
  `(user_id, target_type, target_id)`, target and user indexes).
- **API:** `PUT /api/v1/community/posts/{postId}/reaction {reaction}` and
  `DELETE .../reaction`; `PUT|DELETE
  /api/v1/community/comments/{commentId}/reaction`. All require login
  (`401 unauthenticated` for guests), validate `reaction` (`400
  validation_error` for missing/null body field, `400 invalid_request` for an
  unknown enum value), resolve only published targets (`404 post_not_found` /
  `comment_not_found` for pending, rejected, missing or block-hidden targets)
  and enforce `community-reaction-user` (default 120/h per user) on every
  mutation. Writes are an atomic PostgreSQL `INSERT ... ON CONFLICT DO UPDATE`
  (no duplicate rows under concurrent clicks) and a scoped delete. Responses
  return the updated summary `{targetId, targetType, counts:{SUPPORT,PAW},
  total, myReaction}`; `POST/GET` post and comment responses embed the same
  `reactions` object (`myReaction` is null for guests).
- **Blocks/visibility:** for authenticated viewers, reaction counts exclude
  authors hidden by mutual blocks in either direction before totals are summed
  (guests see all reactions); authenticated users cannot react to content
  authored by someone hidden from them (including comments by a blocked author
  or comments under a blocked post author's post). Removing one's own reaction
  still works after being blocked and returns counts filtered by the same block
  visibility. No author identity is exposed in summaries.
- **Export/erasure/cleanup:** JSON export adds `communityReactions` (own
  reaction rows with target type/id, reaction, timestamps). Deleting a comment
  removes its reactions; deleting a post removes reactions on the post and on
  all its comments; account erasure removes the user's own reactions and every
  reaction targeting the user's posts/comments (including comments on the
  user's posts).
- **Frontend:** `ReactionBar` on `/community` feed post cards and on published
  comment items: «Поддержать»/«Лапа» pills with counts; guests get static
  read-only chips with count-aware accessible labels and no buttons;
  authenticated users toggle set/switch/remove with disabled pending state,
  `aria-pressed` active highlight, `aria-busy` group and inline localized
  errors (e.g. `rate_limited`) that keep the previous state. Other lists
  (own posts/comments) do not duplicate reaction controls.
- **Tests/live (P2-5):** `CommunityReactionsIntegrationTest` (2 Testcontainers
  tests: idempotent set/switch/remove, validation/auth/pending-target guards,
  guest vs viewer summaries, comment reactions, export, cleanup on comment/post
  delete; block-hidden counts, write guards, remove-after-block and erasure
  cleanup) and `RateLimitIntegrationTest.communityReactionsAreRateLimitedPerUser`.
  Full backend `./mvnw -B verify` passed **104 tests** (3:50). Playwright
  `tests/reactions.spec.ts` (2 scenarios ×2: authenticated set/switch/remove +
  rate-limit error on post and comment; guest read-only chips) and full suite
  **130 tests** (mobile + desktop); lint/typecheck/build 0. Live check against
  real backend + PostgreSQL V24 + Mailpit/MinIO passed **223 assertions**:
  V24 schema/constraints/indexes, auth/validation/pending-target guards,
  set/repeat/switch/remove counts and DB rows, viewer-specific feed summaries,
  export, comment reactions/own list, block-hidden counts and write guards,
  post/comment delete and erasure cleanup, hashed-only `community-reaction-user`
  buckets, clean logs with no emails/tokens/markers/peppers, synthetic rows
  cleaned; backend stopped, port 8080 free.
- **Limits / not in this slice:** only the two fixed reaction types on
  community posts/comments (no reactions on lost pets, reviews, places or dog
  cards); no reaction notifications, digests, ranking or trending; no admin
  moderation of reactions (they are aggregate-only and live on published
  content); no realtime counters; reaction counts in «Мои публикации»/«Мои
  комментарии» are not rendered as controls; reaction set/emoji design and
  abuse/brigading detection remain open product/ops questions.

### Place comments (P2-6)

- **Scope:** top-level comments on **published non-demo place cards** only (no
  replies/threading, editing, photos, reactions or effect on the place rating/
  reviews). Public comments are readable without login (newest first; block-
  hidden authors excluded mutually for authenticated viewers). Creating a
  comment requires login; demo places return `400 comment_not_allowed` and
  hidden/missing places `404 place_not_found`.
- **Schema:** `V25__place_comments.sql` adds `place_comments` (place FK with
  `ON DELETE CASCADE`, author FK, body 1..1000 trimmed chars,
  `moderation_status` `NEEDS_REVIEW`/`PUBLISHED`/`REJECTED` with
  moderation/auto-publish checks, `published_at`, `moderated_by/at`, rejection
  reason/comment, `auto_published`, place/queue/author indexes) and extends
  moderation action/target checks plus `moderation_appeals`, `content_reports`
  and `user_blocks` target checks with `PLACE_COMMENT`
  (`PLACE_COMMENT_PUBLISHED`/`REJECTED`/`APPEAL_UPHELD`/`_OVERTURNED`).
- **API:** `GET /api/v1/places/{placeId}/comments?limit=&offset=` (public,
  newest first, default limit 20, max 50, offset 0..10000, invalid `400
  invalid_filter`; hidden/missing place `404 place_not_found`),
  `GET /api/v1/places/{placeId}/comments/mine` (authenticated; own comments in
  any status), `POST /api/v1/places/{placeId}/comments {body}` (authenticated,
  `place-comment-user` 20/h; regular users `NEEDS_REVIEW`, trusted publishers
  immediately `PUBLISHED` with `autoPublished=true`, no moderator, no queue
  entry; validation `400 validation_error`), and
  `DELETE /api/v1/places/comments/{commentId}` (author-only `204`, foreign/
  missing `404 comment_not_found`). Since P2-11 list/own/create responses
  include the public `author` summary (`username`, display name, signed avatar,
  trusted badge), never account id/email; hidden/disabled/deleted profiles
  yield `author:null`; moderation/admin queues stay anonymous.
- **Moderation/appeals/admin:** pending comments join the shared queue as
  `PLACE_COMMENT` with `placeComment {commentId, placeId, placeName, body}`;
  `POST /api/v1/moderation/place-comments/{id}/approve|reject` publish or reject
  with the shared rejection vocabulary, audit actions and moderation-topic
  notifications to the comment author; repeat decision `409 moderation_conflict`.
  Rejected comments use the 14-day single appeal flow (`targetType=PLACE_COMMENT`,
  admin uphold/overturn publishes the comment). Admin overview, publications
  filter (`type=PLACE_COMMENT`), reports and appeals include place comments with
  «Комментарий к месту» titles/previews.
- **Reports/blocks:** `POST /api/v1/reports` and `POST /api/v1/blocks` accept
  `PLACE_COMMENT` for published comments on publicly visible places (own content
  rejected, pending/hidden/missing `404`); blocks stay mutual and hide comment
  authors in place comment lists as well as the other surfaces. Admin reports
  show title «Комментарий к месту», body preview and author email.
- **Export/erasure:** JSON export adds `placeComments` (place name, body,
  moderation status/timestamps/rejection fields/`autoPublished`); blocks list
  includes `PLACE_COMMENT`. Erasure deletes own place comments; a place removed
  on author erasure (no reviews) cascades its comments.
- **Frontend:** non-demo `/places/{id}` renders `PlaceComments` with a lazy
  newest-first list (loading/empty/error/retry, pagination «Показать ещё
  комментарии», P2-11 `AuthorLink`/neutral fallback, report/block actions), a moderation-aware
  form (trusted hint/instant notice or moderation notice, validation, disabled/
  pending states, inline errors, guest login hint), and «Мои комментарии к
  месту» (statuses, pending/published hints, rejection reason + appeal form,
  delete). `/moderation` adds «Комментарии к местам» with comment-to-place
  cards/approve/reject; `/admin` publications filter and report/appeal/audit
  labels cover place comments; `/blocks` shows «Автор комментария к месту».
- **Tests/live (P2-6):** `PlaceCommentsIntegrationTest` (2 Testcontainers tests:
  trusted/untrusted moderation, queue, approve/reject/appeal overturn/audit,
  notifications, newest-first pagination, admin publications, delete, export/
  erasure; blocks, reports, mutual hiding and place cascade on erasure) and
  `RateLimitIntegrationTest.placeCommentsAreRateLimitedPerUser`. Full backend
  `./mvnw -B verify` passed **107 tests**. Playwright
  `tests/place-comments.spec.ts` (4 scenarios ×2: regular moderation/error/
  delete, trusted instant publication + blocking a commenter, guest read-only
  view, moderator approve/reject from queue) and full suite **138 tests**
  (mobile + desktop); lint/typecheck/build 0. Live check against real backend +
  PostgreSQL V25 + Mailpit/MinIO passed **169 assertions**: V25 schema/
  constraints/indexes, pending/missing-place guards, validation/auth guards,
  regular pending vs trusted immediate publication, queue view + exclusion,
  approve/reject/appeal overturn with notifications/audit, newest-first order,
  admin publications/reports, blocks mutual hiding, own delete, export, erasure
  and place-cascade cleanup, hashed-only `place-comment-user` buckets, clean
  logs with no emails/tokens/markers/peppers, synthetic rows cleaned; backend
  stopped, port 8080 free.
- **Limits / not in this slice:** place comments do not affect ratings/reviews;
  no replies/threading, editing, photos or reactions on place comments; no
  notifications to a place author/suggestor or subscribers (only moderation
  notifications to the comment author); no comment counts on map/search cards or
  direct comment permalinks; demo places stay non-commentable; rate-limit
  tuning and media moderation for future place photos remain open.

### Telegram-bot phone verification (P2-7)

- **Approach:** phone verification for trusted-author auto-grant now uses a
  **free Telegram bot contact-sharing flow** instead of the legacy email-code
  test mode. Telegram verifies phone ownership at account registration; the bot
  only accepts a contact shared via `request_contact` whose `user_id` equals the
  sender, then stores the normalized E.164 phone on the Doghood account (same
  uniqueness rule and `AppUser.verifyPhone`/trust auto-grant as before). No SMS
  provider is needed for users with Telegram; an SMS fallback for users without
  Telegram remains a future slice.
- **Schema:** `V26__telegram_phone_links.sql` adds `telegram_phone_links`
  (`user_id` FK cascade, unique `token_hash` SHA-256 of the one-time token,
  `status` `PENDING`/`CONSUMED`/`FAILED`/`CANCELLED`, nullable numeric
  `telegram_user_id`/`chat_id`, `failure_code`
  `phone_already_used`/`invalid_phone`/`invalid_contact`, `expires_at`,
  `created_at`, `consumed_at`, state/expiry checks, user/telegram indexes). The
  plaintext token, phone numbers and Telegram names/usernames are not stored
  in this table; account erasure deletes links and tombstones phone/trust
  fields.
- **Flow/API:** `POST /api/v1/me/phone/telegram/start` (authenticated,
  `phone-code-user` 5/h) cancels previous pending links, creates a 32-byte
  base64url token (stored only as SHA-256, TTL `DOG_TELEGRAM_LINK_TTL` default
  10 min) and returns `{status:"link_ready",botUsername,deepLink,expiresAt}`
  with `https://t.me/<bot>?start=<token>`; `GET
  /api/v1/me/phone/telegram/status` returns `NONE`/`PENDING`/`EXPIRED`/`FAILED`
  (with `errorCode`)/`VERIFIED` plus own phone/trust fields. `POST
  /api/v1/telegram/webhook` (Telegram Bot API, `X-Telegram-Bot-Api-Secret-Token`
  checked in constant time; `403 forbidden` otherwise, `503
  telegram_unavailable` when disabled, malformed JSON `400 invalid_request`)
  handles: `/start <token>` (binds the Telegram user/chat if the token is
  pending/unexpired and not bound to another Telegram user; replies with the
  «Поделиться номером» `request_contact` keyboard), `/start` without payload
  and unknown/expired tokens (help/invalid replies), and `contact` updates
  (`contact.user_id` must equal the sender; own contact only; pending link
  required and unexpired; phone normalized with the shared normalizer;
  `phone-code-phone` 5/h; duplicate verified phone marks the link `FAILED`
  `phone_already_used`; on success stores the verified phone, consumes the
  link, auto-grants trust if email is verified and replies with
  `remove_keyboard`). Telegram API reply failures are best-effort and never
  roll back verification; bot-authored messages and unsupported updates are
  ignored with `200`.
- **Legacy email test mode:** `/api/v1/me/phone/request` and `/verify` now
  return `503 phone_test_mode_disabled` unless
  `DOG_PHONE_TEST_EMAIL_ENABLED=true` (local diagnostics and tests only; the
  frontend no longer exposes it).
- **Bot setup/operations:** configure `DOG_TELEGRAM_BOT_TOKEN`,
  `DOG_TELEGRAM_BOT_USERNAME`, `DOG_TELEGRAM_WEBHOOK_SECRET`,
  `DOG_TELEGRAM_API_BASE_URL` (default `https://api.telegram.org`),
  `DOG_TELEGRAM_LINK_TTL`, `DOG_TELEGRAM_SEND_TIMEOUT`. Leave token/username
  empty to disable Telegram (`503 telegram_unavailable`). Production requires
  a bot from BotFather and registering the public HTTPS webhook with
  `setWebhook` (`url=https://<host>/api/v1/telegram/webhook`,
  `secret_token=<DOG_TELEGRAM_WEBHOOK_SECRET>`). Helper:
  `node scripts/ops/telegram-webhook.mjs info|set --url https://<host>/api/v1/telegram/webhook|delete`
  reads the token/secret from `.env`/environment, never prints them, and shows
  the current webhook URL host/pending updates/last error. The Bot API
  `sendMessage` payload (`keyboard[0][0]` with `text="Поделиться номером"`,
  `request_contact=true`, `resize_keyboard`, `one_time_keyboard`) is covered by
  `TelegramBotApiClientTest` against a local HTTP stub. The bot token is sent only to
  the Bot API base URL and never logged; live checks replace the API with a
  local stub via `DOG_TELEGRAM_API_BASE_URL`.
- **Frontend:** `/profile` «Телефон и доверенный автор» now calls the Telegram
  start endpoint (disabled pending state, inline localized
  `telegram_unavailable` error), shows «Открыть Telegram-бота» (`target=_blank`
  deep link), «Отменить» and a pending hint with link expiry; polls status and
  refreshes the profile on `VERIFIED` with the trusted-author success notice,
  or shows localized errors on `FAILED` (`phone_already_used`) / `EXPIRED`. The
  legacy email-code form was removed.
- **Tests/live (P2-7):** `TelegramPhoneIntegrationTest` (Testcontainers, real
  PostgreSQL V26 + MockMvc webhooks, recording Telegram bot: start/hash/status,
  auth/webhook-secret/malformed/ignored updates, bind + hijack rejection,
  foreign/own contact, duplicate phone, expiry, Telegram outage resilience,
  auto-trust, erasure) and
  `RateLimitIntegrationTest.telegramPhoneStartsAreRateLimitedPerUser`; legacy
  P2-3 tests explicitly enable the email test mode. Full backend
  `./mvnw -B verify` passed **109 tests**. Updated Playwright
  `tests/trusted-publishers.spec.ts` (Telegram start retry/link/polling/auto-trust)
  → full suite **138 tests**; lint/typecheck/build 0. Live check against real
  backend + PostgreSQL V26 + Mailpit/MinIO + local Telegram Bot API stub passed
  **142 assertions**: V26 schema/constraints/indexes, email test mode
  disabled, start/token hash/status, webhook secret/malformed/ignored/bot
  guards, `/start` bind/help/invalid/hijack guard, foreign vs own contact,
  real HTTP `sendMessage` calls (request_contact/remove_keyboard), duplicate
  phone failure, expiry, Telegram API 500 resilience, start rate limit,
  erasure cleanup, hashed-only buckets, clean logs with no emails/tokens/
  phones/webhook secret/bot token/peppers/markers; synthetic rows cleaned,
  backend stopped, port 8080 free.
- **Limits / not in this slice:** requires the user to have a Telegram account
  with that phone number (an SMS fallback for users without Telegram is still
  open); no phone-number entry UI in Doghood (Telegram shares the account
  phone) and no change-verified-phone UI beyond starting a new verification;
  only `/start` and contact sharing are handled by the bot (no other commands,
  no Telegram Login Widget); no Telegram username/name storage; link history is
  retained until account erasure (only hashes/ids/status), no periodic purge;
  bot token/webhook HTTPS hosting, Bot API monitoring and Telegram
  availability/legal review remain operational/product open items; no
  admin-visible Telegram link history; no SMS yet.

### Photos in community posts (P2-8)

- **Approach:** a community post can carry up to **4 photos** (JPEG/PNG/WebP,
  each ≤10 MB) through the same fail-closed antivirus scan, lossless
  EXIF/GPS/XMP/comment/trailing-data stripping and private S3 storage as dog and
  lost-pet photos. Photos are attached by the post author after creation, share
  the post's moderation decision, and are exposed only as short-lived signed
  URLs; original filenames/client MIME types, storage keys and metadata are
  never returned. There is no separate media-moderation queue in this slice.
- **Schema:** `V27__community_post_photos.sql` adds `community_post_photos`
  (`id`, `post_id` FK `community_posts` cascade, `owner_id` FK `app_users`
  cascade, unique random `storage_key`, `mime_type` restricted to JPEG/PNG/WebP,
  `size_bytes > 0`, `antivirus_checked_at`, `metadata_stripped`, `created_at`,
  ordered post index and owner index). `quarantined_files` gains nullable
  `community_post_id` (FK cascade); its target-present check now accepts a dog,
  lost-pet report or community post and receives an index for post quarantine.
- **Append/delete rules:** `POST /api/v1/community/posts/{postId}/photos`
  (`multipart file`, authenticated, `upload-user` 30/h before validation/scan)
  returns `201` photo metadata + signed URL. Upload is allowed while the post
  is `NEEDS_REVIEW`, or on a `PUBLISHED` `autoPublished` post while its author
  is still a trusted publisher; otherwise `409 post_photo_not_allowed`. This
  prevents adding unreviewed media to a post already approved by a moderator or
  to a post whose author lost trust. Foreign/missing post `404 post_not_found`
  (indistinguishable); fifth photo `409 post_photo_limit_reached` (capacity
  checked under the post row lock after file inspection and again before
  storage). Invalid/oversized/infected files return the shared upload errors
  (`400 unsupported_file_type`/`empty_file`/`invalid_file`, `413
  file_too_large`, `422 file_infected`, `503 file_scan_unavailable`). `DELETE
  /api/v1/community/posts/{postId}/photos/{photoId}` lets the post author
  delete a photo in any post status (`204`, private object removed after
  commit; missing/already deleted `404 photo_not_found`; foreign/missing post
  `404 post_not_found`).
- **Moderation/feed/own list:** the `COMMUNITY_POST` moderation queue view
  includes ordered `photos` signed previews (`communityPost.photos`); own list
  includes photos in any status (rejected/pending only for the author); the
  public city feed includes photos only for published posts, where they are
  visible alongside the text/reactions/comments. Responses expose no account
  id/email, storage key or filename (since P2-9 the author is shown as a public
  username/display-name/avatar summary). Blocking, reports, appeals,
  notifications and reactions continue to target the post as a whole.
- **Quarantine/cleanup/export/erasure:** infected photo uploads create no photo
  row and are isolated in `quarantine/` against `community_post_id` (no dog or
  report target); admin quarantine list exposes `communityPostId` without keys,
  URLs or filenames, and purge deletes the private object (`QUARANTINE_PURGED`).
  Post deletion publishes `CommunityPostDeletingEvent`; photo rows and
  quarantine rows cascade in PostgreSQL and their private MinIO/S3 objects are
  deleted after commit. Account erasure includes `community_post_photos` keys
  in its post-commit object cleanup and removes photo/post/quarantine rows. The
  JSON export adds `communityPostPhotos` with temporary signed links,
  `metadataStripped` and AV timestamp (no keys/filenames).
- **Frontend:** `/community/new` has an optional multi-file picker (client
  checks ≤4 files and ≤10 MB each; JPEG/PNG/WebP accept hint), uploads selected
  photos sequentially after creating the post, shows upload progress, keeps
  already-uploaded photos and failed filenames with «Повторить загрузку фото»
  on partial failure, and explains AV/EXIF/GPS handling. Published feed cards,
  «Мои публикации» and the moderation queue render signed photos via
  `PostPhotoGrid`; own post cards have «Удалить фото N» with inline error
  recovery, removing the photo from both own list and a matching feed card.
- **Tests/live (P2-8):** `CommunityPostPhotosIntegrationTest` (2 tests,
  Testcontainers PostgreSQL V27 + MinIO + stub antivirus: auth/foreign/
  validation, JPEG EXIF/GPS/comment/trailing stripping and PNG pass-through,
  queue previews, own list, public approval, regular-author append lock,
  author delete + object cleanup, per-post limit and slot reuse, rejected post
  lock, post-delete cleanup, trusted grant/revoke append lock/delete, export,
  account erasure, quarantine row/object lifecycle with the stub scanner; and
  infected verdict response with admin quarantine list/purge/post-delete object
  cleanup) and
  `RateLimitIntegrationTest.communityPostPhotosReuseUploadLimitBeforeFileValidation`.
  Full backend `./mvnw -B verify` passed **112 tests**; updated Playwright
  `tests/community.spec.ts` (photo picker validation/partial-failure retry and
  feed/mine photo display + delete with error retry) and
  `tests/moderation.spec.ts` (photo preview) → full suite **142 tests**;
  lint/typecheck/build 0. Live check against real backend + PostgreSQL V27 +
  Mailpit/MinIO + real ClamAV passed **241 assertions**: V27
  schema/constraints/indexes, invalid uploads, real sanitized JPEG/PNG download
  from MinIO, queue/feed/own visibility, append lock, delete + private object
  removal, 4-photo limit/replacement, rejected post rules, post-delete cleanup,
  trusted grant/revoke flow, real ClamAV clean scans + real ClamAV outage
  failing closed (`503`) with no rows, a local zINSTREAM proxy injecting
  `Eicar-Test-Signature FOUND` for `422 file_infected` quarantine + admin
  list/purge + post-delete quarantine cleanup, `upload-user` 429 with
  hashed-only buckets, export signed links, erasure cleanup, clean logs with no
  secrets/PII/markers; synthetic rows and bucket cleaned; backend stopped, port
  8080 free.
- **Limits / not in this slice:** no photos on comments in P2-8 (added
  separately in P2-10), no replies/editing/
  alt-text/order controls or per-photo reports/takedown (reports/blocks target
  the whole post); no additional human media moderation/image classification,
  thumbnails, compression or CDN caching (sanitized originals ≤10 MB are
  served through 5-minute signed URLs); photos are added at post creation with
  retry on the success panel (no add-photo control in «Мои публикации» for an
  existing pending post; deleting/re-posting works); rejected posts keep
  photos visible to their author until post deletion/appeal; photos on a
  trusted post remain after trust revocation (only appends are blocked) and
  authors still manage their own photos; author profiles/follows were added
  separately in P2-9.

### Author profiles, follows and personal feed (P2-9)

- **Approach:** Instagram-like public identity for community authors plus a
  composed personal feed. Every account gets a unique `@username`, optional
  display name/bio and an optional private AV/EXIF-checked avatar; a public
  profile page shows avatar, display name, handle, trusted badge, bio,
  publications/followers/following counters, follow/unfollow and a grid of
  published community posts. Community post/comment responses include a
  public `author` summary with a link to `/u/{username}`; moderation/admin
  queues stay anonymous. The personal feed is assembled from followed authors
  first and city recommendations second, with a reserved `PROMOTED` source for
  future advertising (no ads, ad accounts or fake items are added in this
  slice).
- **Schema:** `V28__author_profiles_and_follows.sql` adds
  `owner_profiles.username` (NOT NULL, unique, lowercase, 3–30
  `[a-z0-9._]` starting/ending alphanumeric; existing rows backfilled as
  `user_<12 hex>`), `display_name` (≤80), `bio` (≤300) and
  `profile_updated_at`; `profile_avatars` (`user_id` PK FK cascade, unique
  random storage key, MIME JPEG/PNG/WebP, size > 0, AV/EXIF flags,
  `created_at`); `author_follows` (`id`, follower/followee FKs cascade, unique
  pair, no-self check, followee index); and `quarantined_files.avatar_user_id`
  with the four-way target-present check and index.
- **Profile API/privacy:** `GET /api/v1/profiles/{username}` (public, optional
  viewer token) returns `{username, displayName, bio, trustedPublisher, avatar,
  postsCount, followersCount, followingCount, following, self}` and never
  account UUID, email, phone, city, role, trust source or follower lists.
  New registrations get a neutral `user_<12 hex>` handle so onboarding is not
  blocked; handles can be changed and are normalized lowercase. Display name
  and bio are trimmed plain text (bio allows newline/tab; other control chars
  rejected; blank becomes null). `PATCH /api/v1/me/profile` (`profile-update-user`
  20/h) returns the extended own `OwnerProfileResponse`; invalid fields
  `400 validation_error`, unchanged duplicate handle `409 username_taken`.
  Missing, deleted, admin-disabled or blocked (either direction for an
  authenticated viewer) profiles/posts all return `404 profile_not_found`.
- **Avatars:** `PUT /api/v1/me/profile/avatar` (`upload-user` 30/h) accepts
  JPEG/PNG/WebP ≤10 MB by magic bytes, runs the shared fail-closed AV scan and
  lossless EXIF/GPS/comment/trailing stripping, stores only sanitized bytes
  under a random private key and returns a signed URL in the own profile.
  Replacing/deleting removes old private objects after commit; infected uploads
  return `422 file_infected` and enter private quarantine with `avatar_user_id`
  (no dog/report/post target), visible as `avatarUserId` in the admin quarantine
  list without key/path/filename. `DELETE /api/v1/me/profile/avatar` is
  idempotent (`200` with `avatar:null`).
- **Follows/blocks:** `POST /api/v1/profiles/{username}/follow` and
  `DELETE .../follow` (`follow-user` 60/h) are idempotent, return
  `{following, followersCount, followingCount}`, reject self with `400
  follow_self` and hidden profiles with `404 profile_not_found`. Blocks remain
  mutual: creating a block publishes `UserBlockedEvent`, deletes follows in both
  directions and hides profile/grid for the blocked pair; guests still see the
  public profile; unblocking restores visibility but not follows. Follows from
  admin-disabled accounts remain in rows but profiles are hidden; erasure
  removes them.
- **Personal feed/future ads:** `GET /api/v1/community/posts?feed=for-you`
  requires authentication + completed profile city and returns followed
  authors' published posts across all cities first (`feedSource:"FOLLOWING"`,
  newest first), then published posts from the viewer's city by not-yet-followed
  authors (`CITY_RECOMMENDED`), excluding the viewer and all blocked authors.
  `offset`/`limit` span the combined sequence and `total` is the sum; posts
  outside the viewer's city only appear when their author is followed. The
  legacy city feed (`GET /api/v1/community/posts` without `feed`, explicit
  `cityId`, and all guest reads) keeps the previous chronological behavior with
  `feedSource:"CITY"` on items. `PROMOTED` is a reserved enum source for a
  future advertising feed section; invalid `feed` → `400 invalid_filter`,
  anonymous `feed=for-you` → `401 unauthenticated`. Public profile grid
  `GET /api/v1/profiles/{username}/posts?limit=&offset=` returns only the
  author's `PUBLISHED` posts newest first; `postsCount` matches that published
  count. `GET /api/v1/me/export` adds `account.username/displayName/bio/avatar`
  (signed link) and `authorFollowing` (usernames/display names).
- **Frontend:** `/u/[username]` is the public Instagram-like profile (avatar or
  initials, name, `@username`, trusted badge, bio, counters, published post
  cards with signed photo grids, follow/unfollow pending/error/success states,
  «Войти, чтобы подписаться» CTA for guests, error/retry state). `/profile`
  gains «Публичный профиль» with avatar preview/upload (auto file picker,
  size hint, inline infected error/retry)/remove, `@username`, display name and
  bio fields, client validation, `username_taken` inline error, success notice
  and «Открыть мой профиль». Feed cards and comments use `AuthorLink`
  (avatar/name/`@handle`/trusted badge; neutral «Пользователь Doghood» fallback
  for legacy mocks); signed-in `/community` calls `feed=for-you` and shows
  «Подписки»/«Рекомендации города» source badges, while guests keep the city
  feed. Existing queue UI remains anonymous.
- **Tests/live (P2-9):** `AuthorProfilesIntegrationTest` (Testcontainers
  PostgreSQL V28 + MinIO + stub AV: defaults/validation/uniqueness, public
  profile privacy/trusted badge, avatar EXIF strip/replace/infected
  quarantine/admin purge/repeat delete, follows/idempotency/auth/self, profile
  published-only grid, composed feed ordering/sources/paging/exclusions/legacy
  compatibility, block follow cleanup/profile hiding/unblock, author summaries
  on posts and approved comments, export with avatar/following, account erasure
  cleanup with avatar + quarantine objects) and
  `RateLimitIntegrationTest.profileUpdatesAndFollowsAreRateLimitedPerUser`.
  Full backend `./mvnw -B verify` passed **114 tests**; Playwright
  `tests/author-profiles.spec.ts` adds 3 scenarios (profile editor with
  validation/conflict/avatar retry/removal + own profile; feed source badges →
  public profile → follow retry/unfollow; guest profile login CTA) → full suite
  **148 tests**; lint/typecheck/build 0. Live check against
  real backend + PostgreSQL V28 + Mailpit/MinIO + real ClamAV (through a local
  zINSTREAM proxy that forwards clean scans and injects `FOUND` for the
  quarantine marker) passed **254 assertions**: V28
  schema/constraints/indexes, default/generated and updated profiles, privacy
  and duplicate validation, sanitized avatar upload/replace via MinIO, injected
  infection quarantine/admin list/purge, follow/unfollow/idempotency/self/auth,
  profile published-only grid, composed feed pages/sources/legacy fallback,
  block follow removal + mutual hiding + unblock, export avatar/following links,
  avatar delete, erasure cleanup (avatar/quarantine/follows/posts), hashed-only
  rate-limit buckets for new rules, clean logs with no PII/secrets/markers;
  synthetic rows/bucket cleaned, backend stopped, port 8080 free.
- **Limits / not in this slice (P2-9):** public profile lists followers/following
  only as counts in P2-9 (list screens were added later in P2-12); no follow
  notifications/digests; author links were community-only in P2-9 (added
  elsewhere in P2-11); no profile report/block-profile flow from profile header
  (block
  existing content authors), reserved/impersonation handle policy, username
  rename redirects or verified badge beyond `trustedPublisher`; no stories/
  highlights/media tabs; recommendation ranking is deterministic “followed
  authors newest first, then city newest first” without ML/viewed-state
  deduplication; `PROMOTED` has no ad product/policy/targeting yet; admin
  account block does not delete follow rows (profiles hidden at read time), and
  export covers own profile/avatar/following but not third-party follower lists.

### Photos in community comments (P2-10)

- **Approach:** a community comment can carry up to **2 photos**
  (JPEG/PNG/WebP, each ≤10 MB) through the same fail-closed antivirus scan,
  lossless EXIF/GPS/XMP/comment/trailing-data stripping and private S3 storage
  as post, lost-pet and avatar images. Photos are attached by the comment author
  after creation, share the comment's moderation decision, and are exposed only
  as short-lived signed URLs; original filenames/client MIME types, storage keys
  and metadata are never returned. There is no separate media-moderation queue.
- **Schema:** `V29__community_comment_photos.sql` adds `community_comment_photos`
  (`id`, `comment_id` FK `community_comments` cascade, `owner_id` FK `app_users`
  cascade, unique random `storage_key`, `mime_type` restricted to JPEG/PNG/WebP,
  `size_bytes > 0`, `antivirus_checked_at`, `metadata_stripped`, `created_at`,
  ordered comment index and owner index). `quarantined_files` gains nullable
  `community_comment_id` (FK cascade); its target-present check now also accepts
  a comment and receives a comment-quarantine index.
- **Append/delete rules:** `POST /api/v1/community/comments/{commentId}/photos`
  (`multipart file`, authenticated, `upload-user` 30/h before validation/scan)
  returns `201` photo metadata + signed URL. Upload is allowed while the comment
  is `NEEDS_REVIEW`, or on a `PUBLISHED` `autoPublished` comment while its author
  is still a trusted publisher; otherwise `409 comment_photo_not_allowed`. This
  prevents adding unreviewed media to a comment already moderated or to a
  comment whose author lost trust. Foreign/missing comment `404
  comment_not_found`; third photo `409 comment_photo_limit_reached` (capacity
  checked before and under the comment row lock after file inspection). Invalid/
  oversized/infected files return the shared upload errors (`400
  unsupported_file_type`/`empty_file`/`invalid_file`, `413 file_too_large`,
  `422 file_infected`, `503 file_scan_unavailable`). `DELETE
  /api/v1/community/comments/{commentId}/photos/{photoId}` lets the comment
  author delete a photo in any comment status (`204`, private object removed
  after commit; foreign/missing comment `404 comment_not_found`, missing/already
  deleted photo `404 comment_photo_not_found`).
- **Moderation/public lists:** the `COMMUNITY_COMMENT` moderation queue view
  includes ordered signed `photos` in `communityComment.photos`; own list
  `GET /api/v1/community/comments/mine` includes photos for any status (still
  only visible to the author until moderation); public comment lists include
  photos only for published comments on a published post, alongside the public
  `author` summary (P2-9). Queue/admin views remain anonymous; responses expose no
  storage keys/filenames/emails. Blocking, reports, appeals, reactions and
  notifications continue to target the comment as a whole.
- **Quarantine/cleanup/export/erasure:** infected comment-photo uploads create no
  photo row and are isolated in `quarantine/` against `community_comment_id`
  (no dog/report/post target); admin quarantine list exposes `communityCommentId`
  without keys, URLs or filenames, and purge deletes the private object. Deleting
  a comment (by author) publishes `CommunityCommentDeletingEvent`: photo rows and
  quarantine rows cascade in PostgreSQL and their private MinIO/S3 objects are
  deleted after commit. Deleting a post cascades its comments' photos and
  quarantined files and removes their objects too. Account erasure collects
  `community_comment_photos` and comment-quarantine `storage_key`s (own comments
  and comments on the erased author's posts) for post-commit object deletion.
  The JSON export adds `communityCommentPhotos` with temporary signed links,
  `metadataStripped` and AV timestamps, with no keys or filenames.
- **Frontend:** `CommunityComments` adds an optional photo picker (up to 2
  JPEG/PNG/WebP files, ≤10 MB each, client checks with inline errors), uploads
  selected photos sequentially after creating the comment, shows progress,
  keeps already-uploaded photos and failed filenames with «Повторить загрузку
  фото» on partial failure, and renders own/others' comment photos via
  `PostPhotoGrid`. «Мои комментарии» show comment photos and «Удалить фото N»
  with inline error recovery and feed refresh. `/moderation` shows photo
  previews and an AV/EXIF hint on community-comment queue cards.
- **Tests/live (P2-10):** `CommunityCommentPhotosIntegrationTest` (2
  Testcontainers PostgreSQL V29 + MinIO + stub AV tests: pending comment photos
  validation/JPEG strip/PNG pass-through/limit/own list/queue/approval/late
  append lock/delete + object cleanup/export; trusted append + revoke
  lock/cleanup; rejected comment lock/cleanup; post delete cascade; account
  erasure cleanup; infected quarantine/admin list/purge/comment-delete cascade
  and erasure cleanup) and
  `RateLimitIntegrationTest.communityCommentPhotosReuseUploadLimitBeforeFileValidation`.
  Full backend `./mvnw -B verify` passed **117 tests**; new Playwright
  `tests/comment-photos.spec.ts` (3 scenarios ×2: regular commenter photo
  validation/partial-failure retry/photo-delete error retry; trusted immediate
  comment photos + feed comment photo rendering; moderator queue previews and
  empty-photo omission) → full suite **154 tests**; lint/typecheck/build 0. Live
  check against real backend + PostgreSQL V29 + Mailpit/MinIO + real ClamAV
  (clean scans + real ClamAV outage fail-closed; local zINSTREAM proxy injects
  `Eicar-Test-Signature FOUND` for the quarantine marker) passed **257
  assertions**: V29 schema/constraints/indexes, invalid uploads, sanitized
  JPEG/PNG download from MinIO, pending/public/own/queue visibility, approval and
  append locks, two-photo limit, own delete + 404 signed URL, export signed
  links, trusted grant/revoke flow, rejected comment lock/cleanup, ClamAV outage
  `503` with no rows, injected infection `422 file_infected` quarantine + admin
  list/purge + comment-delete cleanup, post cascade cleanup, commenter erasure
  and post-author erasure cleanup (including commenter objects on the erased
  post), hashed-only upload buckets, clean logs with no PII/secrets/markers;
  synthetic rows/objects cleaned, backend stopped, port 8080 free.
- **Limits / not in this slice:** no replies/threading, comment editing, image
  alt-text/reordering, image compression/thumbnails/CDN or per-photo reports/
  takedown (reports/blocks target the comment); no standalone media-moderation
  queue or automatic image classification; photos remain attached to the
  comment (no move/copy across comments), rejected comments keep photos visible
  only to their author until deletion/appeal, and photos on a trusted comment
  remain after trust revocation (only new appends are blocked); adding photos in
  «Мои комментарии» after creation is not offered (only at comment creation with
  retry on the success message); public author links outside community were
  added in P2-11; place photos were added in P2-13; comment reactions on place
  comments and more
  cities remain future P2 work.

### Public author links outside community (P2-11)

- **Approach:** reuse the P2-9 public author summary on the remaining public
  content surfaces: published place reviews, published place comments,
  publicly readable lost-pet reports and opt-in public dog cards. Each response
  embeds `author {username, displayName, avatarUrl, avatarUrlExpiresAt,
  trustedPublisher}` linking to `/u/{username}`; account UUIDs, emails, phones,
  cities, roles and trust sources are never exposed. Moderation/admin queues
  remain anonymous, and hidden/disabled/deleted profiles produce `author:null`
  (the UI keeps the neutral «Пользователь Doghood» fallback).
- **Backend:** `AuthorDirectoryService.summariesForAuthors` is called in batches
  by `ReviewService`, `PlaceCommentService`, `LostPetReportService` and
  `DogService`; DTOs `PlaceReviewResponse`, `PlaceCommentResponse`,
  `LostPetReportResponse` and `PublicDogResponse` gain the optional `author`
  field. Review/comment/dog-owner list responses batch-load summaries; single
  create/mine/detail responses load the caller/owner summary. Existing block
  filtering stays in place (blocked authors' reviews/comments/lost pets/dog
  cards remain hidden mutually for authenticated viewers; guests see the public
  content and author link), and published content of admin-disabled authors
  stays visible with `author:null` because the public profile is hidden.
- **Frontend:** `AuthorLink` now renders in place review cards
  (`/places/{id}`), place comments (`PlaceComments`), public lost-pet feed cards
  (`/lost-pets`), the opt-in public dog directory (`/dogs`) and public dog card
  (`/dogs/{id}`), with compact avatar/name/@handle/trusted badge and neutral
  fallback for legacy/missing summaries. No write controls are exposed to
  guests; author links are read-only navigation to the public profile.
- **Tests/live (P2-11):** `AuthorLinksIntegrationTest` (Testcontainers
  PostgreSQL V29 + MinIO + stub AV: published review author on create/mine/list
  and queue anonymity; trusted place comment author on create/list/mine;
  lost-pet report author on feed/detail/mine and queue anonymity; public dog
  card/directory author; block hiding for viewer while guests still see author;
  admin-disabled author yields `author:null`; erasure removes content). Full
  backend `./mvnw -B verify` passed **118 tests**; new Playwright
  `tests/author-links.spec.ts` (2 scenarios ×2: place review/comment author
  links + neutral fallback + profile navigation; lost-pet cards + public dog
  directory/card author links + fallback) → full suite **158 tests**;
  lint/typecheck/build 0. Live check against real backend + PostgreSQL V29 +
  Mailpit/MinIO passed **228 assertions**: V29 applied, profile
  setup, review/comment/lost-pet/dog author summaries via real endpoints,
  moderation queue anonymity, block hiding with guest visibility, admin-blocked
  author fallback, lost-pet author erasure, hashed-only buckets, clean logs with
  no PII/tokens; synthetic rows cleaned, backend stopped, port 8080 free.
- **Limits / not in this slice (P2-11):** no public follower/following list
  screens in P2-11 (added later in P2-12); no follow notifications/digests; no
  author links on admin or moderation views; no place photos in P2-11 (added
  later in P2-13), no comment
  threading/editing or reactions on other content types; admin-disabled
  authors' public content remains readable with the neutral fallback until
  separately moderated; profile handles are public identifiers, so authors
  should avoid reusing personal data in handles.

### Follower and following list screens (P2-12)

- **Approach:** public Instagram-like list pages for an author's followers and
  following, linked from the profile counters. The backend reuses the public
  `AuthorSummaryResponse` and `AuthorDirectoryService`; list entries add
  `following` (whether the current viewer follows the listed author) and `self`
  (whether the listed author is the viewer). Account UUIDs/emails, storage keys
  and moderation/admin data are never exposed.
- **API:** `GET /api/v1/profiles/{username}/followers?limit=&offset=` and
  `GET /api/v1/profiles/{username}/following?limit=&offset=` (public GET, optional
  viewer token, `public-read` rate limit) return
  `{items:[{author, following, self}], total, limit, offset}` ordered by follow
  creation newest first. Only public accounts are listed: deleted/disabled
  profiles and authors hidden from the authenticated viewer by mutual blocks
  are excluded before `total`/paging (`summariesForAuthors` + block-visibility
  filtering), while guests see all public accounts. Hidden/missing target
  profiles return `404 profile_not_found`; invalid paging returns `400
  invalid_filter` (`limit` 1..50 default 20, `offset` 0..10000). Profile
  counters remain the raw follow totals in this slice (disabled accounts may be
  counted but are omitted from lists).
- **Frontend:** `/u/{username}` profile counters link to
  `/u/{username}/followers` and `/following` (`Подписчики: N`,
  `Подписки: N`). The shared `AuthorRelationsList` screen shows the header, link
  back to the profile, loading/error/retry, empty state, summary, paginated
  `Показать ещё`, `AuthorLink` rows with trusted badge and inline follow/unfollow
  controls (`Подписаться`/`Отписаться`, pending, localized inline error and
  success notice) for authenticated viewers; guests see a login hint and no
  buttons; self rows show «Это вы». Mobile layout stacks rows/buttons, desktop
  keeps row actions on the right.
- **Tests/live (P2-12):** `AuthorLinksIntegrationTest` adds a second
  Testcontainers test covering disabled/blocked filtering, guest/viewer/self
  flags, paging/validation, unfollow, user-block hiding with guest visibility
  and admin-disabled profile 404s. Full backend `./mvnw -B verify` passed
  **119 tests**; new Playwright `tests/author-follow-lists.spec.ts` (2 scenarios
  ×2: guest retry/pagination/empty next list + profile navigation; signed-in
  flags/unfollow/follow error retry/self row) → full suite **162 tests**;
  lint/typecheck/build 0. Live check against real backend + PostgreSQL V29 +
  Mailpit/MinIO passed **156 assertions**: profile setup, follows,
  disabled follower filtering, pagination/validation, guest/viewer/self flags,
  unfollow, block hiding with guest visibility, admin-disabled profile 404,
  hashed-only buckets, clean logs with no PII/tokens; synthetic rows cleaned,
  backend stopped, port 8080 free.
- **Limits / not in this slice:** no follow notifications/digests; follower list
  is visible to guests (public profiles; no private-account mode); no mutual-
  follower badges/search/sorting beyond newest-follow order; list reads load
  ordered follow ids and filter visibility in memory (fine for MVP, future
  optimization may move filtering/paging into SQL); profile counters may differ
  from list total when disabled accounts are counted; no export of third-party
  follower lists; no ads/promoted entries in lists.

### Moderated place photos (P2-13)

- **Approach:** an authenticated user can attach photos (JPEG/PNG/WebP ≤10 MB)
  to a published non-demo place card. Every uploaded photo starts
  `NEEDS_REVIEW` and becomes public only after moderator approval; rejection
  supports the shared reason vocabulary, single appeal within 14 days and
  admin overturn. Up to 6 active (pending + published) photos are allowed per
  place; authors can delete their own photos in any status. Photos are
  anonymous public media (no author summary/reports/blocks in this slice).
- **Schema:** `V30__place_photos.sql` adds `place_photos` (place/author FKs,
  unique random storage key, JPEG/PNG/WebP + size > 0 checks, AV/EXIF fields,
  moderation state checks, place/queue/author indexes), extends
  `quarantined_files` with nullable `place_id` (place cascade, target-present
  check now accepting place photos too, index) and extends moderation action,
  target and appeal checks with `PLACE_PHOTO`/`PLACE_PHOTO_*` codes.
- **API:** `GET /api/v1/places/{placeId}/photos?limit=&offset=` (public,
  published newest first, default limit 12/max 50, offset 0..10000, invalid
  `400 invalid_filter`, hidden/missing `404 place_not_found`, `public-read`
  limit), `GET /api/v1/places/{placeId}/photos/mine` (authenticated, any own
  status), `POST /api/v1/places/{placeId}/photos` (multipart `file`,
  `upload-user` 30/h before validation/scan, fail-closed ClamAV, EXIF/GPS/
  comment stripping, private MinIO object, `201` `NEEDS_REVIEW` photo with
  signed URL; demo `409 place_photo_not_allowed`, limit `409
  place_photo_limit_reached`, invalid uploads use shared 400/413/422/503
  errors) and `DELETE /api/v1/places/{placeId}/photos/{photoId}` (author-only
  in any status, `204`, object removed after commit, foreign/missing `404
  place_photo_not_found`). Moderation queue `type=PLACE_PHOTO` previews
  `placePhoto {photoId, placeId, placeName, photo}`; `POST
  /api/v1/moderation/place-photos/{id}/approve|reject` publish/reject with
  audit actions, notifications and repeat-decision `409 moderation_conflict`.
  Appeals use `POST /api/v1/appeals` with `targetType=PLACE_PHOTO`; admin
  appeals list shows «Фото места» and overturn publishes the photo.
- **Quarantine/export/erasure:** infected uploads store nothing in
  `place_photos` and are quarantined against `quarantined_files.place_id`
  (admin quarantine exposes `placeId`, no key/path/filename; purge removes the
  object). `GET /api/v1/me/export` adds `placePhotos` (place id, MIME/size,
  moderation status, metadataStripped, AV timestamp, temporary signed link).
  Erasing an uploader removes own place photos and quarantine rows/objects;
  erasing the suggested owner of a place with no reviews deletes the place and
  cascades photos/quarantine and their private objects.
- **Frontend:** `PlacePhotos` on non-demo `/places/{id}` shows the public
  photo gallery (loading/error/retry/empty, guest login hint) and, for signed-in
  users, an upload picker (client size validation, pending/AV-EXIF hints,
  localized error), own photo cards with status badges, pending/published
  hints, rejection reason + appeal form, and «Удалить фото» with inline error
  recovery. `/moderation` adds «Фото мест» filter/cards with signed previews and
  «Опубликовать фото»; `/admin` publications filter, appeal previews, audit
  labels and quarantine metadata cover place photos.
- **Tests/live:** `PlacePhotosIntegrationTest` (2 Testcontainers tests with
  MinIO + stub AV: validation/clean JPEG strip/PNG/pending/hide/queue/approve/
  reject/appeal/overturn/limit/slot reuse/delete/export/erasure/audit; outage
  fail-closed/infected quarantine/admin list/purge/erasure cascade). Full
  backend `./mvnw -B verify` passed **121 tests**; new Playwright
  `tests/place-photos.spec.ts` (4 scenarios ×2: guest gallery error/retry +
  login hint; signed-in upload validation/error retry/delete error retry;
  rejected photo appeal; moderator queue preview/approve/filter) → full suite
  **170 tests**; lint/typecheck/build 0. Live check against real backend +
  PostgreSQL V30 + MinIO + real ClamAV (clean scans + zINSTREAM proxy injecting
  `Eicar-Test-Signature FOUND` for the quarantine marker) passed
  **158 assertions**: V30 schema/indexes/constraints, upload
  validation, sanitized JPEG/PNG from MinIO, pending/public/own/queue
  visibility, moderation approve/reject/appeal overturn, 6-photo limit + slot
  reuse, delete object removal, export links, infected quarantine/admin
  list/purge, uploader erasure, place-owner erasure cascade of photos/
  quarantine/objects, hashed-only `upload-user`/`public-read` buckets, clean
  logs with no PII/secrets/markers; synthetic rows/objects cleaned, backend
  stopped, port 8080 free.
- **Limits / not in this slice:** no trusted-publisher auto-publication for
  place photos (all pre-moderated per decision #15); no reports/blocks/author
  links on individual place photos; no photos attached directly in the place
  suggestion flow (photos attach after approval); no photo editing/reordering,
  primary-photo selection, thumbnails/compression/CDN or separate human media
  queue; limit is checked without a place row lock (small race can exceed 6
  under simultaneous uploads); rejected photos remain visible only to their
  author until deletion/appeal; no direct place deletion API except account
  erasure cascade.

### Pilot city Novosibirsk (P3-1)

- **Schema/API:** `V31__launch_city.sql` adds `cities.is_launch_city` (NOT NULL
  default false, partial unique index enforcing at most one launch city) and
  sets the existing Новосибирск directory row to launch city. `CityResponse`
  and `GET /api/v1/cities` expose `isLaunchCity`; featured order/IDs remain
  unchanged.
- **Frontend:** `CityPicker` (used by onboarding and `PublicCityChooser`)
  shows a «Пилотный город» badge on the launch city, heading «Города» and an
  honest hint that Новосибирск is the pilot city while other featured cities
  remain test cities.
- **Tests/verification:** `AuthAndOnboardingIntegrationTest` asserts
  `isLaunchCity` true only for Новосибирск in featured/search responses
  (full `./mvnw -B verify` passed **121 tests**); Playwright
  `tests/launch-city.spec.ts` covers the badge, heading, hint and selection in
  mobile+desktop (full suite **172 tests**; lint/typecheck/build 0). `docs/launch-readiness.md` records the remaining
  main-task plan: real place-base import/review without fabricated data,
  production SMTP/VAPID/Telegram/S3/backups, AV operations and security/legal
  release checks.
- **Limits:** no launch-only feed filtering or automatic city preselection was
  added; see P3-2 below for the ADMIN-only real place import tooling.

### Real place import for the pilot city (P3-2)

- **Schema:** `V32__place_import.sql` adds nullable `source_name` (160) and
  `source_reference` (500) to both `places` and `place_suggestions`, plus
  nullable `imported_at` on `place_suggestions`, with paired/length checks.
  Existing user suggestions/places keep `NULL`s; only imported rows carry
  attribution.
- **API:** ADMIN-only `POST /api/v1/admin/places/import` accepts
  `{sourceName, sourceReference, places:[{name, categorySlug, address, lat,
  lon, description?, visitingRules?, phone?, website?, openingHours?}]}`.
  `sourceName` (1..160) and `sourceReference` (1..500) are trimmed and must not
  contain control characters; `places` must contain 1..100 rows. Rows reuse the
  user-suggestion validation/category lookup (`PlaceInputValidator`); any
  malformed row rejects the whole request atomically with
  `400 {"code":"validation_error","message":"Place import is invalid: places row N contains invalid fields"}`
  (raw input values are never echoed). Successful imports return
  `200 {created, skipped, suggestionIds}` with no importer identity or source
  payload. The endpoint does not generate or fabricate data.
- **Moderation flow:** every new row becomes a hidden `NEEDS_REVIEW` place
  (`source=MODERATOR_IMPORT`, `is_demo=false`, no `lastVerifiedAt`) in the single
  launch city (Новосибирск, independent of the admin's profile city) and a
  `PENDING` suggestion attributed to the importing ADMIN (`suggested_by`,
  `imported_at`, `source_name`, `source_reference`). Nothing is auto-published
  even if the admin is trusted. Rows queue in
  `GET /api/v1/moderation/queue?type=PLACE_SUGGESTION` and are approved/rejected
  through the existing endpoints: approval carries the suggestion's
  `sourceName`/`sourceReference` onto the place and publishes it as
  `MODERATOR_VERIFIED` with `lastVerifiedAt`; rejection keeps it hidden. Exact
  duplicates (same launch city, category, trimmed name and address,
  case-insensitive, within the batch or against any existing place row) are
  skipped and counted; a transaction-scoped advisory lock serializes concurrent
  imports. Queue suggestion views expose `place.sourceName`/`sourceReference`;
  public place detail exposes `sourceName`/`sourceReference`; importer
  email/id is never exposed publicly or to moderators. Audit uses the existing
  `PLACE_APPROVED`/`PLACE_REJECTED` actions only (no separate import action or
  misleading verification).
- **Frontend:** `/admin` adds the ADMIN-only «Импорт мест» tab (intro with
  real-data/permitted-source policy, source name/reference fields, JSON places
  textarea with documented format and category codes, client-side validation,
  loading/error/retry, success summary with created/skipped counts and
  suggestion IDs, overview refresh). `/moderation` place-suggestion cards show
  the import source attribution; `/places/{id}` shows «Источник импорта» when
  present. Playwright `tests/place-import.spec.ts` covers the auth gate, client
  validation, server-error retry, success summary and queue attribution +
  approval using explicit synthetic mocks.
- **Tests:** `PlaceImportIntegrationTest` covers ADMIN-only auth, validation
  (including atomic rollback), duplicate skip, pending/hidden state until
  approval, queue attribution without importer identity, approval/rejection,
  carried source reference on public detail, existing audit actions and test
  cleanup with synthetic fixtures only.
- **Limits:** the endpoint takes no city/district field (always the single
  launch city) and has no batch history/undo endpoint; source licence/terms
  confirmation and the actual Novosibirsk dataset remain content/ops work
  tracked in `docs/launch-readiness.md`.

### Production configuration guard and readiness report (P3-3)

- **Profile/guard:** `application-prod.properties` disables `springdoc.api-docs`
  and `springdoc.swagger-ui` by default (`SPRINGDOC_API_DOCS_ENABLED` /
  `SPRINGDOC_SWAGGER_UI_ENABLED` can only turn them back on explicitly, and
  the readiness guard then reports `api-docs` FAIL). `ProductionReadinessGuard`
  is active only with `SPRING_PROFILES_ACTIVE=prod`: it runs
  `LaunchReadinessService` before the application becomes ready and throws
  `IllegalStateException` listing only failed check ids (never secret values,
  property values or details).
- **Checks (15):** `launch-city` (single `is_launch_city` row, Новосибирск),
  `datasource` (strong non-default DB password), `storage` (HTTPS non-local S3
  endpoint, non-default access/secret keys, bucket), `demo-fixtures` (must be
  off), `antivirus` (`clamav` + quarantine on), `rate-limit` (enabled + strong
  non-default pepper), `phone` (strong code pepper, test email mode off),
  `smtp` (real non-local host, auth + STARTTLS, credentials present),
  `mail-from` (real sender domain, not `.example`/`.invalid`/`.test`/local),
  `public-urls` (HTTPS non-local frontend base, `.../verify-email`,
  `.../family`), `cors` (HTTPS non-local origins only, no `*`), `api-docs`
  (disabled), `geocoding` (HTTPS base + non-placeholder User-Agent when
  enabled; disabled is WARN), `telegram` (username+token+strong webhook secret
  when enabled, partial/placeholder config FAIL, fully disabled WARN) and
  `web-push` (complete VAPID pair + non-placeholder subject + allowed hosts;
  fully disabled WARN). Password/pepper/access-key checks reject known local
  defaults, values containing `change-me`/`replace`, values starting with `<`,
  and secrets shorter than 24 characters.
- **API/UI:** ADMIN-only `GET /api/v1/admin/launch-readiness` returns
  `{ready, profile, passed, warnings, failed, checks:[{id, status, title,
  detail}]}` with `ready = failed == 0`; other roles receive the usual
  `401`/`403` `{code,message}` errors. `/admin` adds the ADMIN-only
  «Готовность» tab showing summary counts/profile, per-check status badges and
  details, loading/error/retry and refresh without displaying secrets. The
  guard and report run in every profile (so local defaults are honestly shown
  as FAIL), but only `prod` blocks startup.
- **Template/tests/verification:** `.env.production.example` lists the expected
  production variables with placeholders only (no real secrets; copied
  placeholders fail the guard). `LaunchReadinessServiceTest` (6 tests) covers
  pass/fail/warning cases, secret non-disclosure and guard behavior;
  `LaunchReadinessIntegrationTest` covers ADMIN-only auth, the real launch-city
  row, honest failure reporting, absence of secret values in the HTTP response
  and unified `404 not_found` for missing resources (so disabled API docs no
  longer fall through to `500`); Playwright
  `tests/launch-readiness.spec.ts` (6 projects-tests) covers the auth gate,
  blocked/ready+warning summaries, error/retry and mobile+desktop layout. Full
  backend `./mvnw -B verify` passed **130 tests**; full Playwright passed
  **182 tests**; frontend typecheck/lint/build are clean. A live check against
  the real jar + PostgreSQL (`52 assertions`) confirmed fail-fast startup with
  local defaults, successful `prod` startup with a complete synthetic config,
  `ready=true` with 13 PASS / 2 WARN, `404` for disabled API docs, configured
  CORS enforcement and no secret values in the report or logs, with zero
  synthetic rows left after cleanup.
- **Limits:** this guard covers backend runtime configuration only, not
  frontend build-time `NEXT_PUBLIC_*` variables, DNS/SPF/DKIM/DMARC, TLS/WAF,
  backup/restore drills, live provider delivery or legal/licence approvals;
  those remain operational launch-readiness items in `docs/launch-readiness.md`.

### Backup and restore drills (P3-4)

- **PostgreSQL:** `scripts/ops/db-backup.mjs` streams a `pg_dump` custom-format
  archive from the Docker Compose database container to gitignored
  `backups/postgres/` and writes `.sha256` plus a manifest (PostgreSQL/pg_dump
  versions, latest successful Flyway version + history count, public tables,
  extensions, stable anchor counts `cities`/`place_categories`; no secrets).
  `scripts/ops/db-restore-drill.mjs` verifies file name/size/SHA-256, restores
  into a fresh `doghood_restore_drill_*` temporary database, verifies tables,
  extensions, Flyway version/count, anchor counts and functional PostGIS, then
  always drops the temporary database (9 checks; tampered backups are rejected
  before any database is created; the source database is never modified).
- **Local MinIO:** `scripts/ops/storage-backup.mjs` tars the compose bucket
  directory and writes `.sha256`/manifest with archive hash, file count, total
  bytes and a sorted per-file content fingerprint; `storage-restore-drill.mjs`
  rejects unsafe archive paths or tampered checksums, extracts into a temporary
  directory inside the container, compares the fingerprint and always removes
  the temp directory (6 checks; live bucket untouched). Explicitly a local
  compose drill, not a production S3 backup mechanism.
- **Docs/verification:** `docs/operations.md` documents drill commands, restore
  safety rules, production managed-PITR/S3 backup requirements, monitoring and
  open RPO/RTO/retention decisions. Live check against real PostgreSQL + MinIO
  created a synthetic object (then removed it), ran both backups + restore
  drills, rejected malformed identifiers and tampered DB/storage backups, and
  finished with **35 assertions passed** and zero leftover temp
  databases/directories/synthetic objects. `backups/` was added to `.gitignore`.
  No backend/frontend runtime code changed in P3-4; the full application checks
  were still rerun after the slice: backend `./mvnw -B verify` passed **130
  tests**, Playwright passed **182 tests**, frontend typecheck/lint/build clean
  (two initial full backend runs hit the known MinIO/S3 container flake;
  affected classes passed in isolation and the final full run was clean).

### Security headers and release audit (P3-5)

- **Backend (`SecurityConfig`):** all API responses, including `401`/`403`
  error envelopes, send `X-Content-Type-Options: nosniff`,
  `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`,
  `Permissions-Policy: camera=(), microphone=(), geolocation=()` and (only on
  requests seen as HTTPS) `Strict-Transport-Security: max-age=31536000;
  includeSubDomains`. TLS termination/trusted forwarded headers stay a proxy
  deployment setting (HSTS is not emitted for plain HTTP local requests).
- **Frontend (`next.config.ts`):** every Next.js response sends
  `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`,
  `Referrer-Policy: strict-origin-when-cross-origin` (keeps origin for OSM tile
  attribution without leaking paths/queries), `Permissions-Policy: camera=(),
  microphone=(), geolocation=()` and `Cross-Origin-Opener-Policy: same-origin`.
  No blocking CSP yet: Next.js inline scripts/service worker/OSM tiles need a
  nonce/hash design and browser tests; tracked in the audit.
- **Tests/audit:** `SecurityHeadersIntegrationTest` covers headers on public
  health and protected `401` API responses; Playwright
  `tests/security-headers.spec.ts` (4 project-tests) covers headers and login
  page rendering on mobile+desktop. Full backend `./mvnw -B verify` passed
  **131 tests**, full Playwright passed **186 tests**, frontend
  typecheck/lint/build are clean. `docs/security-release-audit.md` records
  the self-audit of auth/IDOR/uploads/rate limits/privacy/config/backups,
  `npm audit` = 0 vulnerabilities on 2026-12-26 (406 dependencies, all and
  production-only), and the remaining external items (TLS/HSTS at edge, CSP,
  backend Maven SCA/SBOM, real providers, admin 2FA/process, legal/privacy,
  independent penetration test, production-topology restore drill).
- **Limits:** P3-5 is engineering hardening and a self-audit, not an external
  penetration test; no application runtime behavior changed besides response
  headers, and no backend dependency scanner is configured yet.

### Follow-up: profile navigation and automatic role trust

- **Bottom nav «Профиль»:** now opens the owner's public Instagram-like profile
  `/u/{username}` when the account is onboarded (active state matches own
  profile and its followers/following subpages); `/profile` remains the
  account/settings + public-profile editor reached from «Редактировать
  профиль» (and still the fallback for guests/incomplete profiles). Profile
  editing and account actions are unchanged. Playwright
  `tests/author-profiles.spec.ts` covers tab href/active state, navigation to
  the own profile and the edit link back to `/profile`.
- **Automatic trust for roles:** `MODERATOR`/`ADMIN` have the effective
  «Доверенный автор» flag automatically via `AppUser.isTrustedPublisher()`
  (`ROLE` source derived at read; not persisted), so moderation bypass, own
  profile/badge, public profiles/author summaries, `/admin` users list and
  account export all agree. `AdminUserService.changeTrust` rejects manual
  trust changes for role-trusted accounts (`409 admin_conflict`); role
  promotion/demotion takes effect immediately. `TrustedPublisherIntegrationTest`
  adds coverage (admin auto-trust, promote/demote, instant moderator post,
  export, rejected manual revoke); Playwright covers the moderator profile and
  admin user-card source/disabled control.
- **Verification:** full backend `./mvnw -B verify` passed **132 tests**; full
  Playwright passed **190 tests** (mobile + desktop); frontend
  typecheck/lint/build clean. App restarted afterwards with the new backend jar
  and frontend production build.

### Design refresh D1: themes, settings and seamless feed

- **Theme system:** `design-system/tokens.css` now defines complete light and
  dark token sets; `ui.css` was migrated off hardcoded colors and
  `design-system/redesign.css` (loaded last) provides the new mobile-first visual
  language. `ThemeProvider` (`lib/theme-store.tsx`, `useSyncExternalStore`) and an
  inline pre-paint boot script support «Системная / Светлая / Тёмная» themes
  persisted in `localStorage["doghood-theme"]` (device UI preference only),
  live `prefers-color-scheme` changes, cross-tab sync and dynamic
  `theme-color`. Native controls/scrollbars follow `color-scheme`.
- **Settings hub `/settings`:** gear icon (`SettingsGearLink`, aria-label
  «Настройки») in the header of the owner's public profile and `/profile`.
  Sections: appearance (3 accessible theme buttons with `aria-pressed`),
  security (change-password form with client validation + server error/success
  states), notifications (link to full `/notifications` preferences/Push),
  account/profile and blocked authors. Staff navigation also lives here now:
  `MODERATOR`/`ADMIN` see «Модерация» → `/moderation`, `ADMIN` additionally sees
  «Админ-панель» → `/admin`; these links were removed from `/profile`.
  Backend adds
  `PATCH /api/v1/me/password` (`ChangePasswordRequest`, BCrypt verification,
  same-password rejection, other sessions revoked while the current one stays
  valid, `change-password-user` 5/h rate limit, no password logging) and
  `ChangePasswordIntegrationTest`.
- **Shell/feed/profile:** floating translucent glass bottom dock with active
  pill; max content width 560px; redesigned home (guest hero, nearest
  reminders, discovery tiles), seamless community feed (no per-post cards,
  hairline dividers, full-bleed 1:1/4:5 photo grid, rounded inline comments
  panel), modern own/public profile with post grid and gear, and token-driven
  restyling of every remaining page (map/places, lost pets, dogs, family,
  notifications, blocks, moderation, admin, auth/onboarding).
- **Feed actions refinement:** published own posts start straight with the post
  text (no «Опубликовано» badge or publication hint; pending/rejected keep their
  moderation status/appeal UI). Every post has a three-dot `PostMenu`: own
  posts get «Удалить публикацию», other authors' posts get «Пожаловаться» and
  «Заблокировать автора» (the report form / block confirmation opens inline
  below the post). Under a post there are only icon controls: heart
  (`SUPPORT`), paw (`PAW`) with numeric counts and a comment-bubble toggle —
  no visible «Поддержать»/«Лапа» text labels. Own published posts in «Мои
  публикации» also show the same reaction/comment icons.
- **Session/attachments/Telegram follow-up:** the bearer token is stored in
  tab-scoped `sessionStorage["doghood-session-token"]` and revalidated via
  `GET /api/v1/me` on boot, so reloads/hard navigations in the same tab keep the
  user signed in (logout, deletion and tab close clear it; expired/revoked
  tokens are dropped silently). Post/comment photo attachment uses a paperclip
  icon (`PhotoAttachButton`) with the native file input visually hidden; the
  verbose «Фото к комментарию…»/format-and-size hint copy was removed (selected
  count/filenames and validation/upload errors remain). Telegram phone flow:
  `TelegramBotApiClient` now throws a token-free error on non-2xx Bot API
  responses, `TelegramBotApiClientTest` verifies the actual `sendMessage`
  payload (`keyboard[0][0]` «Поделиться номером» + `request_contact=true`), and
  `scripts/ops/telegram-webhook.mjs info|set|delete` helps register/inspect
  the public HTTPS webhook (local backend previously created a deep link but
  never received `/start <token>` because no public webhook was configured).
- **Tests/audit:** visual system, tokens, UX decisions and open design follow-ups
  are in `docs/design-system.md`. Playwright adds
  `tests/settings-theme.spec.ts` (gear → settings, theme computed color and
  persistence after reload, password validation/error/success); full suite
  passed **194 tests** (mobile + desktop), frontend typecheck/lint/build clean,
  backend full verify passed **136 tests** (includes password change and
  `TelegramBotApiClientTest`). No
  server-side permissions changed beyond the new password endpoint and rate
  limit rule.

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
scripts/    ops/*.mjs local/staging backup + restore-drill tools (Node + Docker)
docs/       Architecture decisions, open questions, launch readiness, operations, security audit, design system
docker-compose.yml   Local Postgres/PostGIS + MinIO + Mailpit + ClamAV
```

## Current state / limits

- Working: dev infrastructure, health endpoint, unified `{code, message}` error
  envelope, Flyway migrations, PostGIS, Spring Security with hashed opaque
  bearer sessions and operational roles, email + password accounts requiring
  email confirmation through a single-use emailed link (transactional
  `email_outbox`, SMTP, generic rate-limited resend, Mailpit locally; P0-1),
  moderation workflow with a 24 h SLA indicator, mandatory rejection reasons +
  comments, single-use author appeals decided by an ADMIN, user reports on
  published content, account blocks with session revocation and an ADMIN-only
  panel with users/moderators, reports, appeals, publications, blocks and an
  append-only audit journal (P0-2), pre-storage ClamAV scanning with fail-closed
  outages, lossless EXIF/GPS/XMP/comment/trailing-data stripping for
  JPEG/PNG/WebP, byte-for-byte scanned private PDFs and a private quarantine
  with ADMIN metadata list/purge + audit (P0-3), irreversible account deletion
  with password + phrase confirmation, tombstoned anonymized audit references,
  S3/attachment cleanup and a JSON data export with temporary signed attachment
  links (P0-4), database-backed fixed-window rate limiting/anti-spam with hashed
  identifiers and 429/Retry-After headers plus anonymous read access to public
  cities, places, published reviews, active lost pets, published community posts
  and opt-in dog cards (P0-5), Leaflet/OpenStreetMap map with address geocoder
  proxy and attribution (P1-1), household invitations and owner/FAMILY_ADMIN/
  MEMBER permissions for shared dogs, photos, health journal, attachments and
  reminders (P1-2), per-topic email/Web Push notification preferences,
  VAPID subscription management, push outbox/dispatcher and reminder/
  moderation/lost-pet/community notifications (P1-3), and improved lost-pet
  reports: one-time +30-day extension, private AV/EXIF-stripped found/no-profile
  report photos with quarantine + admin target metadata, complaints, closing
  after found and city-local notifications (P1-4), city-scoped opt-in public dog
  card directory with name/breed and sex search, `PUBLIC_DOG_CARD` reports in the
  shared admin queue, immediate opt-out/block hiding and dedicated search/card
  anti-scraping rate limits (P1-5), user-level blocking across community posts,
  lost-pet reports, place reviews and public dog cards with mutual
  feed/detail/review/directory/notification hiding, `/blocks` management,
  `block-user` rate limiting and export/erasure integration (P2-1/P2-2),
  trusted publishers (`Доверенный автор` flag via ADMIN grant or email+phone
  verification, instant publication of community posts, lost pets, reviews and
  places with `auto_published` tracking; phone verification via the free
  Telegram bot, with the legacy email test mode disabled by default, P2-7),
  community comments on published posts (P2-4: pre-moderation with the
  trusted-author bypass, rejections/appeals, reports/blocks on comments,
  post-author notifications, `community-comment-user` rate limit, export/
  erasure), reactions on published community posts and comments (P2-5:
  `SUPPORT`/`PAW`, one per user per target, atomic set/switch, idempotent
  remove, block-aware counts, `community-reaction-user` rate limit, export/
  erasure cleanup, no pre-moderation or notifications), owner profile with
  city/locale onboarding and later city change, searchable
  directory of Russian cities (four featured test cities), dog
  profiles CRUD (own dogs plus household-shared read/write rules), optional dog
  profile photo, opt-in public dog card, private
  health journal with attachments, reminders with recurrence/history, places
  directory with PostGIS nearby search, filters, detail cards and gated demo
  fixtures, place suggestions, moderated reviews with averages, the moderation
  queue with an audit trail, lost/found pet reports with approximate zones,
  expiry, author close and moderation, and the city-local community feed with
  pre-moderation, own-post statuses, author deletion, up to four
  AV-scanned/EXIF-stripped private post photos per post (P2-8), P2-9 public
  author profiles (username/display name/bio/trusted badge/private AV-scanned
  avatar), follows, author links on community posts/comments and the
  `feed=for-you` personal feed (followed authors first, city recommendations
  second, reserved `PROMOTED` ad source), and P2-10 photos in community
  comments (up to 2 AV-scanned/EXIF-stripped private images per comment, signed
  URLs in comments/own list/moderation previews, pending/trusted append rules,
  author deletion and quarantine/export/erasure cleanup), and P2-11 public author
  links on place reviews/comments, lost-pet reports and public dog cards (same
  public `author` summary, neutral fallback, anonymous moderation queues).
- Frontend flows: mobile-first auth/onboarding with city search, email
  confirmation at `/verify-email` (pending screen with resend, token
  verification, invalid/expired-link recovery and manual resend request), dog
  CRUD, dog profile tabs for photo/visibility, health journal, reminders, home
  nearest reminders, public map/place search on `/map` and place detail on
  `/places/{id}` with published reviews (login CTA for write/report actions),
  place suggestion form on `/places/suggest`, profile city change, the public
  lost-pet board and creation form on `/lost-pets` and `/lost-pets/new` (report
  photo/linked-dog preview, optional photo upload, +30-day extension, close
  after found), the
  public city feed on `/community` (signed-in personal `feed=for-you` with
  «Подписки»/«Рекомендации города» badges) and `/community/new` post form (photo picker
  for up to 4 JPEG/PNG/WebP files, client-side count/size validation, upload
  progress/retry after partial failure and sanitized-photo hints), author links
  with avatars/names in feed cards and comments, the Instagram-like public
  profile `/u/[username]` (avatar/name/@handle/trusted badge/bio/counters,
  follow/unfollow with pending/error/success, published post grid, guest login
  CTA), and the `/profile` «Публичный профиль» editor (validation/conflict,
  avatar upload with EXIF/AV hint/error retry and removal, own-profile link),
  signed photo
  grids in the feed, «Мои публикации» and the moderation queue, own-photo
  deletion in «Мои публикации» (with inline error recovery), expandable
  comments under published posts (loading/empty/error/retry, post
  comment/trusted instant publication, own statuses, report and block comment
  authors, optional photo picker for up to 2 JPEG/PNG/WebP files with client
  validation, sequential upload progress/retry after partial failure and signed
  comment photo grids), reaction chips/buttons «Поддержать»/«Лапа» with counts on feed posts
  and published comments (guest read-only chips, active `aria-pressed` state,
  disabled pending state, inline errors), «Мои комментарии» with moderation statuses, rejection appeal and
  delete (any status), comment photos with own-photo deletion and inline error
  recovery, moderation queue comment-photo previews, P2-11 public author links
  with neutral fallback on place review cards, place comments, lost-pet cards
  and the public dog directory/card, report forms and «Заблокировать автора» confirm/error/reload flow, the
  public lost-pet
  board and place-reviews list with the same block action, «Заблокировать
  автора» on the public dog card (card hides after blocking), the `/blocks` page
  linked from `/profile` (blocked-author list with all source labels,
  unblock with error/success, loading/retry/empty/guest states), the profile
  «Телефон и доверенный автор» card (Telegram deep-link button, «Открыть
  Telegram-бота» pending state with status polling, trusted badge and source;
  legacy email test-mode UI removed) with trusted-aware intros/buttons/success states
  on `/community/new`, `/lost-pets/new`, `/places/suggest` and `/places/{id}`,
  admin user cards with phone/trust badges and manual grant/revoke, a guest city chooser for map/city feeds, author rejection notices with
  appeal forms/statuses, the moderator queue on `/moderation` with SLA text and
  a reject-reason form, upload security hints/errors on dog photo and health
  the private dog photo/health/reminder pages with role-aware controls for
  `OWNER`/`FAMILY_ADMIN`/`MEMBER`, the `/family` page for invitations and
  household roles, public opt-in dog directory at `/dogs` (city chooser,
  name/breed and sex filters, reset, summary, load-more, error/empty states) and
  public opt-in dog card at `/dogs/{id}` (safe fields, report form for
  authenticated users or guest login CTA), profile data export and
  irreversible account deletion (password + `УДАЛИТЬ`, success screen), the
  family page `/family` (invite by email/role, change role, remove member,
  revoke pending invite, shared-with-me list, accept/decline via email link
  with login return redirect), role-aware dog/health/reminders pages (member
  read-only plus reminder completion; family admin can care for pets but not
  change visibility/delete/manage access), the `/notifications` page (topic ×
  email/push matrix, push device connect/disconnect/delete-all with browser
  permission and service-worker registration, disabled/loading/error/saved
  states), Web Push service-worker `push`/`notificationclick` handling, and the
  ADMIN-only panel on `/admin` (overview, reports, appeals, publications,
  users/blocks, quarantine, audit journal and the P3-2 «Импорт мест» tab for
  real place candidates). All pages cover loading, empty,
  error, success and disabled states, including localized `rate_limited` errors.
- Household access is implemented (P1-2): `OWNER` has full control; invited
  `FAMILY_ADMIN`/`MEMBER` users see shared dogs in their dog/reminder lists and
  get server-enforced permissions described above. A user outside the household
  receives the same `404 dog_not_found` as for a missing dog, which prevents
  IDOR and pet-id enumeration; shared-dog insufficient role returns `403
  forbidden`.
- All five planned P1 slices (maps, family access, notifications, lost-pet
  improvements, public dog card discovery/anti-scraping), P2-1/P2-2 user-level
  blocking across community posts, lost pets, place reviews and public dog
  cards, P2-3 trusted publishers with phone verification and instant
  publication, P2-4 community comments with moderation/trusted bypass,
  reports, blocking and notifications, P2-5 reactions on published posts and
  comments with block-aware counts, P2-6 place comments with
  moderation/trusted bypass, reports/blocking and own lists, P2-7 free
  Telegram-bot phone verification (contact-sharing deep-link flow), P2-8
  community post photos (up to 4 per post, fail-closed AV, EXIF/GPS stripping,
  private signed URLs, moderation previews, author deletion, quarantine/export/
  erasure cleanup), P2-9 author profiles/follows/personal feed
  (Instagram-like public profile + private AV-scanned avatar, follow/unfollow,
  published-only profile grid, author summaries on community posts/comments,
  composed FOLLOWING → CITY_RECOMMENDED feed with reserved PROMOTED slot,
  block-aware visibility and export/erasure cleanup), P2-10 community
  comment photos (up to 2 per comment, fail-closed AV, EXIF/GPS stripping,
  private signed URLs, queue previews, pending/trusted append rules, author
  deletion, quarantine/export/erasure cleanup), P2-11 public author links on
  place reviews/comments, lost-pet reports and public dog cards (public author
  summary linking to `/u/{username}`, neutral fallback, anonymous moderation
  queues), P2-12 follower/following list screens (public paginated lists,
  visible-account filtering, viewer flags, inline follow/unfollow) and P2-13
  moderated place photos (up to 6 active per place, pre-moderation,
  rejection/appeal/overturn, quarantine/export/erasure cleanup) are
  implemented. Still not implemented:
  radius-based lost-pet alerts (current nearby notifications are city-local;
  open question #17); **P2** place comment
  replies/editing/photos and reactions on place comments, follow notifications
  and ads (`PROMOTED` reserved only). An SMS fallback for
  users without Telegram is not connected yet (P2-7 verifies phones via the
  free Telegram bot; the legacy email test mode is disabled by default). Also not
  implemented: automatic SLA escalation notifications to moderators, content
  takedown after a report (publications decisions cover pending items),
  billing, audit journal export/retention policy, a grace period/legal retention
  policy for deleted accounts, production AV operations/signature monitoring,
  quarantine auto-retention and any release of quarantined bytes, a human
  media-moderation queue, PDF metadata rewriting, a production email
  provider choice, CAPTCHA/spam-scoring anti-bot controls, production rate limit
  tuning/edge WAF policy and public read caching remain open.
- No real places, clinics, reviews, ratings, opening hours or real-user activity
  are seeded. The city directory is real reference data (see attribution above);
  the five demo places are explicitly `demo=true`, labelled as demo and
  unverified in the Москва test city, and are disabled/hidden when
  `DOG_PLACES_DEMO_FIXTURES=false` (the backend default is `false`; local demo
  checks set `DOG_PLACES_DEMO_FIXTURES=true`). User-created suggestions, reviews,
  lost-pet reports, community posts, post photos, comments, reactions, author
  profiles/follows/avatars and public dog cards/
  reports are fictional only in tests/live checks and are cleaned up there (no public cards
  are seeded).
- Slice-2 technical assumptions (not final product decisions): email/password
  with BCrypt, opaque 12-hour session stored as SHA-256 hash, only `ru` locale;
  with P0-1, accounts must confirm their email before a session is issued.
  Slice-4 storage uses an S3-compatible API locally via the legacy MinIO image
  (chosen because official MinIO images were not publicly pullable here); the
  production S3 provider remains open. See
  [docs/open-questions.md](docs/open-questions.md) for all open product
  decisions, including pilot city/district, photo/document policy, retention,
  notification channels, moderation policy, lost-pet expiry/notification rules,
  production rate-limit tuning/CAPTCHA/WAF policy instead of the implemented
  baseline, and map provider.
