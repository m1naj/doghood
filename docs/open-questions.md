# Product decisions, priorities and open questions

Last updated: 2026-12-26. The product owner answered questions #1–#18 and set
the development priorities below. These decisions are binding for upcoming
slices; implementation gaps are listed explicitly so the repository never
claims a decision is done when it is not.

## Development priorities (approved 2026-12-22)

Implementation progress: **P0-1 email confirmation**, **P0-2 moderation
workflow + admin panel**, **P0-3 file security**, **P0-4 account deletion +
data export**, **P0-5 rate limiting/anti-spam + public read access**,
**P1-1 maps (OpenStreetMap + geocoder proxy)**, **P1-2 family access
(invitations, roles and shared pet permissions)**, **P1-3 notifications
(per-topic email/Web Push preferences, VAPID subscriptions/outbox and
reminder/moderation/lost-pet/community events)**, **P1-4 improved lost-pet
reports (one-time +30-day extension, private AV/EXIF-stripped photos for
found/no-profile dogs with quarantine, complaints, closing after found and
city-local notifications)** and **P1-5 public dog card discovery, reports and
anti-scraping (city-scoped opt-in directory with name/breed and sex search,
`PUBLIC_DOG_CARD` reports in the shared admin queue, immediate opt-out/block
hiding and dedicated search/card rate limits)** are implemented (2026-12-22/24;
see the corresponding defaults sections below). **P2-1/P2-2 user-level blocking**
across community posts, lost-pet reports, place reviews and public dog cards
(target authors from any supported content type, mutual feed/detail/review/
directory/notification hiding, `/blocks` management, `block-user` rate limit and
export/erasure integration), **P2-3 trusted publishers** (admin-granted or
email+phone verification flag, instant publication of community posts, lost
pets, place reviews and place suggestions; phone verification via the free
Telegram bot since P2-7, legacy test email mode disabled by default), **P2-4 community comments** (comments on published community
posts with pre-moderation, trusted-author instant publication,
rejections/appeals, reports, blocking and post-author notifications) and
**P2-5 community reactions** (set/switch/remove `SUPPORT`/`PAW` reactions on
published posts and comments with block-aware aggregated counts, rate limit
and export/erasure cleanup; no pre-moderation or notifications) and **P2-6
place comments** (newest-first comments on published non-demo places with
pre-moderation/trusted bypass, rejections/appeals, reports/blocking,
export/erasure and no effect on ratings) and **P2-7 Telegram-bot phone
verification** (free one-time deep link + Telegram contact-sharing flow
replacing the legacy email-code test mode, which is now disabled by default)
and **P2-8 community post photos** (up to 4 private AV-scanned,
EXIF/GPS-stripped JPEG/PNG/WebP photos per post, signed URLs in feed/own
lists/moderation previews, trusted/pending-only appends, author deletion,
quarantine/export/erasure cleanup), **P2-9 author profiles, follows and
personal feed** (Instagram-like public profile with unique @username/display
name/bio/AV-scanned avatar, public profile post grid, follow/unfollow, author
summaries on community posts/comments, `feed=for-you` = followed authors first +
city recommendations second, reserved `PROMOTED` source for future ads,
block-aware visibility and export/erasure cleanup) and **P2-10 community comment
photos** (up to 2 private AV-scanned, EXIF/GPS-stripped JPEG/PNG/WebP photos per
comment, signed URLs in comments/own list/moderation previews,
pending-or-trusted-while-trusted appends, author deletion and
quarantine/export/erasure cleanup), **P2-11 public author links outside
community** (public `author` summary on published place reviews/comments,
lost-pet reports and opt-in public dog cards, linking to `/u/{username}`, with
neutral fallback for hidden/disabled/deleted profiles and anonymous moderation
queues) and **P2-12 follower/following lists** (public paginated
`/api/v1/profiles/{username}/followers|following` and
`/u/{username}/followers|following` screens with visible-account filtering,
viewer `following`/`self` flags and inline follow/unfollow) and **P2-13
moderated place photos** (pre-moderated JPEG/PNG/WebP photos on published
non-demo places, max 6 active, signed URLs, reject/appeal/overturn, quarantine
target `place_id`, export/erasure/place cascade cleanup) are implemented
(2026-12-24/26).
All five P0 slices and all five
planned P1 slices are complete; P2-1, P2-2, P2-3, P2-4, P2-5, P2-6, P2-7, P2-8,
P2-9, P2-10, P2-11, P2-12 and P2-13 are implemented. The pilot launch
foundation is started: **P3-1** marks Новосибирск as the single launch city
(`cities.is_launch_city`, «Пилотный город» badge), and **P3-2** adds the
ADMIN-only import of real place candidates into Новосибирск as PENDING
suggestions + hidden NEEDS_REVIEW cards with source name/reference attribution,
duplicate skipping and the existing moderation queue/review flow (no fabricated
places; `docs/launch-readiness.md` tracks the remaining data/ops work), and
**P3-3** adds production configuration hardening: `SPRING_PROFILES_ACTIVE=prod`
disables API docs and runs a fail-fast readiness guard (15 checks, no secret
values in logs or API), ADMIN sees the same report at
`GET /api/v1/admin/launch-readiness` and `/admin` «Готовность», and
`.env.production.example` documents required production variables with
placeholders. **P3-4** adds local/staging backup + restore-drill scripts under
`scripts/ops/`: PostgreSQL custom dump + SHA-256/manifest and temporary-DB
restore verification (`db-backup.mjs`, `db-restore-drill.mjs`), plus compose
MinIO bucket tar/checksum/content fingerprint and temp-dir restore drill
(`storage-backup.mjs`, `storage-restore-drill.mjs`); `backups/` is gitignored
and the production managed-PITR/S3 runbook is `docs/operations.md`. **P3-5**
adds response security headers to backend + frontend (`SecurityConfig`,
`next.config.ts`), `SecurityHeadersIntegrationTest`, Playwright
`tests/security-headers.spec.ts` and `docs/security-release-audit.md`
(engineering self-audit; `npm audit` clean; CSP/TLS-at-edge, backend SCA,
legal/pen-test/admin 2FA remain open). **D1** is the first full mobile-first
design refresh: light/dark token system with system/light/dark preference
(`localStorage` UI-only), `/settings` hub reached from the profile gear
(appearance, password change `PATCH /api/v1/me/password` with
`change-password-user` rate limit and other-session revocation, notifications
and account links), floating glass bottom dock, redesigned home and seamless
community feed; details in `docs/design-system.md`. The
product
owner changed decision #4 for trusted authors: regular users stay pre-moderated,
while the trusted flag bypasses moderation for those content types, and since
P2-4 the same rule applies to comments on community posts and since P2-6 to
comments on place cards; reactions (P2-5)
are lightweight and not pre-moderated. Production
SMTP provider/sender domain/DNS, a real SMS fallback for users without Telegram
(P2-7 verifies phones via the free Telegram bot), production Telegram bot
token/webhook HTTPS hosting, production VAPID key/contact operations,
operational ADMIN assignment, automatic SLA escalation
notifications, production antivirus operations/retention, the final
legal-retention/grace-period policy for deleted accounts, production rate-limit
tuning/CAPTCHA/WAF policy, trusted-proxy configuration and the production
OSM/Nominatim provider + pre-launch map coverage review remain open
operational/product items.

### P0 — before launch

1. **Registration and email confirmation** (email + password; verification mail) —
   **done (P0-1)**; production email provider is still open (see below).
2. **Moderation workflow and admin panel** (review of all new publications, up to
   24 h SLA, rejection with a reason, appeals; admin users/moderators/reports/posts/
   blocks/audit UI) — **done (P0-2)** with documented technical defaults below
   (no automatic SLA escalation/takedown and audit retention/export still open).
   P2-3 adds a trusted-publisher bypass (see #4 and the P2-3 defaults below);
   P2-4 extends the queue/publications/reports/appeals/audit to comments on
   community posts (see the P2-4 defaults below).
3. **File security** (antivirus scanning, EXIF location stripping, moderation
   scanning of photos/documents) — **done (P0-3)** with documented technical
   defaults below (ClamAV + fail-closed scans, JPEG/PNG/WebP metadata stripping,
   private quarantine + admin purge; production AV operations/auto-retention and
   human media moderation workflow remain open).
4. **Account deletion and data export** (personal data deleted within 30 days,
   except what must be kept by law) — **done (P0-4)** with documented technical
   defaults below (immediate deletion, anonymized tombstone, JSON export with
   temporary links; 30-day grace period and final legal retention list remain
   open).
5. **Rate limiting and anti-spam / abuse protection** — **done (P0-5)** together
   with public read access, with documented technical defaults below (DB-backed
   fixed windows, hashed identifiers, 429/Retry-After, public GET allowlist;
   production thresholds/CAPTCHA/edge WAF tuning remain open).

### P1 — full MVP

- Maps (OpenStreetMap + compatible geocoder; check coverage, cost, licences and
  attribution before launch) — **done (P1-1)** with documented technical
  defaults below (Leaflet + configurable OSM tile URL + cached/throttled
  Nominatim-compatible geocoder proxy; production provider and Novosibirsk
  coverage/POI completeness review remain open).
- Family access (invitations; roles owner, family admin, member; owner manages
  access) — **done (P1-2)** with documented technical defaults below
  (email-invite links, `OWNER`/`FAMILY_ADMIN`/`MEMBER` server permissions on
  shared dogs/health/reminders/files; leave/ownership transfer/per-dog sharing
  and member shared-dog export remain open follow-ups).
- Push notifications and email notifications, configurable per topic (reminders,
  lost pets, moderation, community activity) — **done (P1-3)** with documented
  technical defaults below (per-topic email/push preferences, VAPID Web Push
  subscriptions/outbox, reminder/moderation/lost-pet/community events; automatic
  SLA escalation notifications and production VAPID/SMTP operations remain open).
- Improved lost-pet reports (30-day expiry + 30-day extension, photos for found
  dogs, nearby notifications, reports, closing after the dog is found) — **done
  (P1-4)** with documented technical defaults below (one-time +30-day
  extension, private AV/EXIF-stripped report photos for FOUND/no-profile dogs
  with moderation view + quarantine, P0-2 complaints, author close after found,
  city-local P1-3 notifications; user-location radius targeting remains open).
- Public dog card discovery (opt-in cards, search, reports, protection from
  mass scraping) — **done (P1-5)** with documented technical defaults below
  (city-scoped directory + name/breed/sex search, `PUBLIC_DOG_CARD` reports in
  the shared admin queue, dedicated `public-dog-search`/`public-dog-card` rate
  limits, immediate opt-out/block hiding; ranked/fuzzy search, geolocation
  radius, CAPTCHA/WAF and automatic takedown remain open).

### P2 — growth

- Community next stage: comments, reactions, post photos, author profiles.
  Comments, reactions, post photos, author profiles/follows, comment photos and
  public author links on reviews/place comments/lost pets/dog cards are
  implemented (P2-4/P2-5/P2-8/P2-9/P2-10/P2-11). User-level blocking across the city community feed, lost-pet
  reports, place reviews and public dog cards — **done (P2-1/P2-2)** with
  documented defaults below (mutual hiding in feeds, detail links, review
  lists/ratings, card directory and community/lost-pet notifications, `/blocks`,
  `block-user` rate limit, export/erasure; admin block journal/reasons remain
  open); reports on community posts, lost pets, reviews and public cards —
  **done (P0-2 / P1-5)**. Trusted publishers — **done (P2-3)** with documented
  defaults below (trusted flag via ADMIN grant or email+phone verification,
  instant publication of community posts, lost pets, place reviews and places;
  phone verification now via the free Telegram bot (P2-7), legacy test email
  mode disabled by default). Community comments — **done (P2-4)**
  with documented defaults below (top-level comments on published posts,
  pre-moderation with trusted bypass, rejections/appeals, reports, blocking,
  post-author notification). Reactions on published posts and comments —
  **done (P2-5)** with documented defaults below (`SUPPORT`/`PAW`, atomic
  set/switch, idempotent remove, block-aware counts, rate limit, export/erasure;
  no moderation or notifications). Place comments on published non-demo place
  cards — **done (P2-6)** with documented defaults below (newest-first public
  lists, pre-moderation with trusted bypass, queue/appeals, reports/blocks,
  own lists/deletion, export/erasure; comments never affect ratings). Community
  post photos — **done (P2-8)** with documented defaults below (up to 4 photos
  per post, fail-closed AV + EXIF/GPS stripping, private signed URLs, pending/
  trusted-while-trusted append rules, moderation previews, author deletion,
  quarantine/export/erasure cleanup). Author profiles/follows/personal feed —
  **done (P2-9)** with documented defaults below (unique @username/display
  name/bio/private avatar, public profile + published grid, follow/unfollow,
  author summaries on community posts/comments, `feed=for-you` with FOLLOWING
  then CITY_RECOMMENDED and reserved PROMOTED source, block-aware visibility,
  export/erasure). Community comment photos — **done (P2-10)** with documented
  defaults below (up to 2 photos per comment, fail-closed AV + EXIF/GPS
  stripping, private signed URLs, pending/trusted-while-trusted append rules,
  moderation previews, author deletion, quarantine/export/erasure cleanup).
  Public author links outside community — **done (P2-11)** with documented
  defaults below (public author summary on reviews, place comments, lost-pet
  reports and public dog cards; neutral fallback for hidden profiles; anonymous
  moderation queues). Follower/following lists — **done (P2-12)** with documented
  defaults below (public paginated lists, visible-account filtering, viewer
  `following`/`self` flags, inline follow/unfollow). Moderated place photos —
  **done (P2-13)** with documented defaults below (pre-moderated photos on
  published non-demo places, max 6 active, signed URLs, appeals/overturn,
  quarantine/export/erasure cascade). Separate
  groups and private messages are not needed now.
- Place comment replies/editing/photos and reactions on place comments remain
  open growth. Comment threading/editing, reactions on other content types,
  follow notifications and ads remain open P2 growth.
- Expanded community and additional cities (launch in Novosibirsk first; the
  other test cities stay test; open all of Russia later).

## Decisions and current implementation status

| # | Decision | Current implementation status / what remains |
| --- | --- | --- |
| 1 | Launch starts with **Новосибирск**. Москва, Санкт-Петербург and Красноярск stay test cities. Later open all of Russia. | Directory has all 1116 cities of Russia; the four featured test cities are Москва, Санкт-Петербург, Новосибирск, Красноярск. **P3-1:** `cities.is_launch_city` with a partial unique index marks Новосибирск as the single launch city; `GET /api/v1/cities` exposes `isLaunchCity` and the picker shows «Пилотный город». Featured ordering stays unchanged. **P3-2:** ADMIN-only `POST /api/v1/admin/places/import` + `/admin` «Импорт мест» tab create pending, hidden place candidates in the launch city from a real dataset with source name/reference; moderators approve/reject them in the existing queue. Still open: launch-only discovery/feed defaults, automatic city preselection policy and the curated real Novosibirsk place base/its permitted sources (tracked in `docs/launch-readiness.md`). |
| 2 | Use **OpenStreetMap + a compatible geocoder**. Before launch check coverage, cost, licences and attribution. | **P1-1 implemented with technical defaults:** Leaflet 1.9.4 (BSD-2-Clause) renders OSM raster tiles from configurable `NEXT_PUBLIC_MAP_TILE_URL` (default public `tile.openstreetmap.org`, visible attribution + fixthemap link, no bulk/offline/prefetch, empty URL disables tiles for tests/offline); `GET /api/v1/geo/search` proxies a configurable Nominatim-compatible provider (`DOG_GEOCODING_BASE_URL`, identifying User-Agent, 1 req/s-style throttle, 24h bounded in-memory cache, `ru` locale/`ru` country codes, explicit submit only, no autocomplete, no query logging) and feeds an address-search card + markers on `/map`; place search remains local PostGIS. Public OSM services are best-effort without SLA; pre-launch Novosibirsk coverage/POI completeness check and production self-hosted/commercial provider choice remain open. Optional route template untouched. |
| 3 | Keep the **city feed** of publications; do not add walks/meetups for now. | Slice 8 city-local text feed is implemented (pre-moderation, own statuses, delete). Walks/meetups are intentionally not in scope. |
| 4 | Moderate **all new publications**; review within **up to 24 hours**; rejection **with a reason**; **appeal** possible. | **P0-2 implemented:** unified queue/decisions for places, reviews, lost pets and community posts with 24 h SLA fields (`slaDueAt`/`overdue`, admin overview counts; automatic escalation still not implemented), mandatory rejection reason from a controlled vocabulary + optional comment visible to the author, single appeal within 14 days decided by `ADMIN` (uphold/overturn; overturn publishes the material). **Changed by product owner in P2-3 (2026-12-24):** users with the trusted-publisher flag (`Доверенный автор`) bypass pre-moderation for community posts, lost-pet reports, place reviews and place suggestions and are published immediately with `auto_published=true`; regular users remain pre-moderated. Trust is granted by ADMIN manually or automatically after confirming email + phone (phone verification currently in test email-delivery mode); ADMIN can revoke it even with verified phone/email. **Follow-up:** `MODERATOR` and `ADMIN` roles automatically carry the effective trusted flag (`trustedSource=ROLE`, derived at read and never persisted; promotion grants it, demotion removes role-only trust; manual trust changes for role-trusted accounts return `409 admin_conflict`). **P2-4 (2026-12-25):** comments on community posts follow the same rule: regular users' comments are `NEEDS_REVIEW` until a moderator approves/rejects them (with rejection reason and appeal), trusted authors' comments publish immediately with `auto_published=true`. **P2-6:** comments on published non-demo place cards follow the same pre-moderation/trusted-bypass rule (moderation-topic author notifications, 14-day appeal; comments never change the place rating). **P2-8:** photos attached to a community post share the post's moderation decision (queue previews them; approval publishes them with the post); regular authors can append only while pending, trusted authors only on an auto-published post while still trusted, so an already moderated/revoked post cannot gain unreviewed media. **P2-10:** comment photos follow the same rule for community comments (queue previews; approval publishes them with the comment; regular authors append only while pending, trusted authors only while still trusted on an auto-published comment; max 2 per comment). Rejection reason vocabulary, window and admin decider are technical defaults pending product review; author moderation-decision/appeal notifications are implemented in P1-3, while automatic SLA escalation notifications remain open. |
| 5 | Registration: **email + password, email confirmation**. Phone and social login later. | **Implemented in P0-1:** email + password (BCrypt) with opaque 12-hour bearer sessions; registration creates an unverified account, queues a verification email in `email_outbox` (SMTP; Mailpit locally), and returns no session. Links are single-use, stored hashed and expire after 24 h; login before confirmation returns `403 email_not_verified`; the verification endpoint returns a normal session; resend is generic `202` with a 60 s cooldown. **P2-7** adds optional phone verification via the **free Telegram bot** (one-time deep-link token + `request_contact` phone sharing; verified E.164 phone unique across accounts, 6-digit HMAC code test mode only via `DOG_PHONE_TEST_EMAIL_ENABLED=true` for local/tests and disabled by default). Email+phone verification auto-grants trusted status. Production SMTP provider/sender domain/DNS, Telegram bot token/webhook HTTPS operations and an SMS fallback for users without Telegram remain open; phone/social login later. |
| 6 | Russian language at launch. | API supports `ru` only; other locales are rejected. |
| 7 | **No fabricated places in production**; only real objects. | Demo fixtures are gated by `DOG_PLACES_DEMO_FIXTURES`. The backend application default is now `false` (production-safe); local development opts in with `DOG_PLACES_DEMO_FIXTURES=true`; integration tests that need fixtures set the property explicitly. **P3-2** provides the ADMIN-only import tooling (`POST /api/v1/admin/places/import`, `/admin` «Импорт мест»): it never generates data, requires 1..100 rows with source name/reference, stores them as PENDING suggestions + hidden NEEDS_REVIEW cards, and only manual moderator approval makes a card public (`MODERATOR_VERIFIED`). It does not by itself supply or validate a real dataset: confirming permitted sources/licences and curating real Novosibirsk places remains content/ops work. |
| 8 | Ability to **delete the account and download one's data**. Personal data deleted within 30 days, except what must be retained by law. | **P0-4 implemented:** `GET /api/v1/me/export` downloads own JSON data with temporary signed attachment links; `POST /api/v1/me/delete` requires current password + `УДАЛИТЬ`, erases owned rows and private S3 objects immediately, revokes sessions, frees the email and keeps only an anonymized `deleted+<uuid>@deleted.invalid` tombstone id for referential integrity of audit/moderation history; admin projections hide tombstoned emails. Open: 30-day grace period vs immediate deletion, exact legal retention list, orphan-object reconciliation after failed post-commit S3 deletion. |
| 9 | S3-compatible cloud storage with private files and backups. | S3 SDK v2, private objects, 5-minute signed URLs; local dev uses MinIO. **P3-4** adds local/staging drill tools: `scripts/ops/db-backup.mjs` / `db-restore-drill.mjs` (PostgreSQL custom dump + SHA-256/manifest, temporary restore verification and cleanup) and `storage-backup.mjs` / `storage-restore-drill.mjs` (compose MinIO tar + content-fingerprint restore drill, explicitly not production S3 backup); `backups/` is gitignored and `docs/operations.md` records the runbook. Production managed PostgreSQL PITR/encrypted backups, S3 versioning/replication, offsite copy, retention/RPO/RTO and a live provider restore drill remain open (provider/deployment work). |
| 10 | Family access: invite family members; roles **owner, family admin, member**; owner manages access. | **P1-2 implemented:** owner invites by email (single-use hashed token, 7-day default TTL, email via transactional outbox `/family?invite=` link, 10 invites/hour); only the matching verified email can accept/decline; owner can list members/invitations/shared-with-me, change `FAMILY_ADMIN`↔`MEMBER`, revoke pending invites and remove members (immediate revocation). `OWNER` full control; `FAMILY_ADMIN` edits dog/photo/health/reminders and links shared dog to lost-pet reports, but cannot change public visibility, delete dog or manage access; `MEMBER` reads shared dog/photo/health/reminders and completes reminders. Shared dogs appear in lists with `accessRole`; foreign dogs 404; known shared dog without permission 403. Attachments belong to dog owner; member account deletion removes links without breaking shared data. Open: member leave flow/ownership transfer/per-dog granularity/role-change notifications/shared-dog export for members. |
| 11 | Photos: up to 10 MB, format checks, antivirus, EXIF location stripping; medical documents private. | **P0-3 implemented:** files are scanned before storage by ClamAV INSTREAM (`DOG_FILES_ANTIVIRUS_MODE=clamav`, fail-closed → `503 file_scan_unavailable`); infected uploads are rejected (`422 file_infected`) and isolated in a private quarantine prefix with admin-only metadata list/purge; JPEG/PNG/WebP are structurally validated and stripped of EXIF/GPS/XMP/comments/unknown ancillary/trailing data before the sanitized bytes are stored; the same pipeline covers community post photos (P2-8, up to 4 per post, private signed URLs) and community comment photos (P2-10, up to 2 per comment, private signed URLs); PDFs are kept byte-for-byte but scanned and owner-private; 10 MB limit, magic-byte checks, private signed URLs and cleanup remain. Remaining: production AV engine/host operations, signature updates/monitoring, quarantine auto-retention policy and a human media-moderation queue. |
| 12 | Notifications: **Push + email**; configurable notifications about reminders, lost pets, moderation and community activity. | **P1-3 implemented with technical defaults:** `V17__notifications.sql` adds per-user `notification_preferences` (independent email/push booleans for `REMINDERS`, `LOST_PETS`, `MODERATION`, `COMMUNITY`), `push_subscriptions` and `push_outbox`; reminders/lost pets/moderation default on, community off. `GET /api/v1/notifications/settings`, `PATCH /api/v1/notifications/preferences`, `POST/DELETE /api/v1/notifications/push/subscriptions` (HTTPS + known push-service host allowlist, P-256/16-byte key validation, max 10 devices, no secrets in responses/logs). Notification emails use the transactional `email_outbox`; Web Push uses VAPID + RFC 8291/8188 `aes128gcm` with JDK crypto and a 5-attempt retry outbox, removing subscriptions on 404/410. Events: due reminders to owner + household members (row lock/`last_notified_due_at` prevents duplicates), moderation decisions and appeal outcomes to the author, published lost pets/community posts to matching-city residents excluding the author, all honoring per-topic preferences. Account deletion removes prefs/subscriptions/queued pushes; export includes `notificationPreferences` without push secrets. Frontend `/notifications` + service worker `push`/`notificationclick`. Open: production VAPID contact/subject and SMTP provider, default opt-in wording/consent, automatic SLA escalation to moderators, batching for large city fan-out, digest/quiet hours and per-device labels. |
| 13 | Public dog cards only with the owner's voluntary consent; add public card search, reports and protection from mass scraping. | **P1-5 implemented with technical defaults:** opt-in `publicProfile` cards remain readable by link and are now discoverable through a city-scoped public directory `GET /api/v1/public/dogs?cityId=&q=&sex=&limit=&offset=` (name/breed escaped ILIKE and sex only; city required for guests / profile-city fallback for authenticated callers; no nationwide listing; capped paging 1..50 / offset ≤10000). Only cards with owner consent whose owner is active, non-deleted and onboarded are listed; blocking/deleting the owner or withdrawing consent hides directory + direct card immediately (hidden/private/blocked/missing direct cards all `404 dog_not_found`). Safe fields only: name, breed, sex, age months, signed profile photo — never notes, birth date, owner id/email or contacts. Authenticated users report public cards via `POST /api/v1/reports` target `PUBLIC_DOG_CARD` (hidden/private/unknown `404 report_target_not_found`, own `400 report_own_content`, duplicate `409 report_already_exists`); admin report queue shows «Публичная карточка собаки», `name · breed`, owner/reporter emails and no notes, resolved/dismissed via the existing admin flow. Anti-scraping: dedicated hashed fixed-window rules `public-dog-search` (30/min) and `public-dog-card` (60/min) stacked on `public-read`, both 429 + `Retry-After`, city scoping and opt-out/block hiding. Frontend `/dogs` + `ReportForm` on `/dogs/{id}` + admin label. Open: full-text/fuzzy/ranked search, geolocation-radius search, CAPTCHA/edge WAF/CDN/public caching, automatic takedown or owner notification on report, user-level blocking of guest-visible public cards (authenticated blocks hide cards in P2-2), and whether un-onboarded owners should appear. |
| 14 | Public viewing of allowed materials is allowed; creating publications only after authorization; rate limiting and anti-spam protection. | **P0-5 implemented:** anonymous public GET allowlist for cities, place categories/search/detail, published reviews, active lost-pet feed/detail, published community feed and opt-in dog cards; city feeds require `cityId` for guests; all writes, own lists, profile, dogs/health/reminders, attachments, moderation/admin/export stay authenticated. DB-backed fixed-window rate limits (per IP/email/user, hashed identifiers) return `429 rate_limited` with `Retry-After`/`X-RateLimit-*`; public read limited per anonymous IP or authenticated user. **P1-5** adds city-scoped public dog directory/search and dedicated `public-dog-search` (30/min) / `public-dog-card` (60/min) anti-scraping buckets stacked on `public-read`. Frontend public pages show a guest city chooser and login CTAs for write actions. Remaining: production thresholds/edge WAF/CAPTCHA/spam scoring, trusted proxy headers, caching (open). |
| 15 | Place photos and comments: add later; they must pass moderation. | **Done:** place comments in P2-6 (pre-moderated with trusted bypass); moderated place photos in P2-13 (`place_photos`, pre-moderated for all users including trusted authors, max 6 active per published non-demo place, JPEG/PNG/WebP ≤10 MB with fail-closed AV and EXIF/GPS stripping, private signed URLs, rejection + single appeal + admin overturn, quarantine target `place_id`, export/erasure/place cascade cleanup). Open: photos inside the place-suggestion creation flow, photo reports/blocks/author links, media-moderation queue. |
| 16 | Separate **admin panel** for administrators: users, moderators, reports, publications, blocks and action journal. | **P0-2 implemented:** ADMIN-only `/admin` and `/api/v1/admin/**` with overview, user search/list, `USER`↔`MODERATOR` role toggle, account block/unblock (reason required, sessions revoked, `403 account_blocked`), content reports queue (resolve/dismiss with note), appeals queue (uphold/overturn), all-publications list with state/type filters and pending approve/reject via moderation endpoints, and audit journal (actor/target emails + codes/ids only). **P2-3** adds `PATCH /api/v1/admin/users/{id}/trust` (grant without phone, revoke even with verified phone/email, audited `USER_TRUST_GRANTED`/`USER_TRUST_REVOKED`), phone/trust fields in the users list, and badges/grant-revoke controls in the users tab. **P2-4** adds community comments to the moderation queue (`COMMUNITY_COMMENT`), admin publications, report targets, appeals and audit actions, with comment labels/views in the moderation and admin panels. **P3-2** adds the ADMIN-only «Импорт мест» tab (`POST /api/v1/admin/places/import`) for real place candidates: source name/reference + JSON rows, client/server validation, duplicate skipping, loading/error/retry/success summary, and moderation through the existing publications/moderation views (place-suggestion cards show import source attribution). **P3-3** adds the ADMIN-only «Готовность» tab (`GET /api/v1/admin/launch-readiness`) showing production config pass/warn/fail checks without secrets; the same checks block startup under `SPRING_PROFILES_ACTIVE=prod`. `ADMIN` role itself is still assigned via SQL, never through API; publishing-content takedown from a report is not implemented. |
| 17 | Lost-pet reports: 30-day publication, possible **+30-day extension**; allow photos for found dogs; nearby notifications, reports, closing after found. | **P1-4 implemented with technical defaults:** report approval sets 30-day expiry (`DOG_LOST_PETS_EXPIRY_DAYS`); author can extend an active non-expired report once by +30 days (`POST /lost-pet-reports/{id}/extend`, `DOG_LOST_PETS_EXTENSION_DAYS`, `extendedAt`; second time `409 report_already_extended`, inactive `409 report_not_active`). `V18__lost_pet_improvements.sql` adds `lost_pet_report_photos`; pending `FOUND`/no-profile `LOST` reports accept one private JPEG/PNG/WebP ≤10 MB via `PUT/DELETE .../photo` with magic-byte checks, fail-closed antivirus, EXIF/GPS/comment stripping, signed URLs, moderator queue preview and quarantine support (`quarantined_files.lost_pet_report_id`, nullable `dog_id`); photos lock after approval and linked-dog reports use the profile photo (`409 report_photo_not_allowed`). Content complaints use P0-2 `POST /reports` (`LOST_PET_REPORT`) and the feed form; closing after found is author-only (`POST .../close`); export includes `lostPetReportPhotos` and `extendedAt`, erasure deletes metadata/S3 objects. Published reports notify same-city users via P1-3 `LOST_PETS` preferences (author excluded). Open: user-location radius/frequency targeting (only city is stored), photo replacement/editing after publication and human media queue. |
| 18 | Community next stage: comments, reactions, photos, author profiles, blocking, reports. Separate groups and private messages are not needed now. | **Partially implemented:** slice 8 city text feed, reports on published posts (P0-2), community notifications (P1-3), **P2-1/P2-2 user-level blocking** (block a published content author; mutual hiding across community posts, lost-pet reports, place reviews and public dog cards in feeds, detail links, review lists/averages, directory search and community/lost-pet notifications; `/blocks` list/unblock; 30/h `block-user` limit; export/erasure integration), and **P2-3 trusted publishers** (trusted users publish posts, lost pets, reviews and places without pre-moderation). **P2-4** adds top-level comments on published community posts: regular comments are pre-moderated (queue/reject/appeal), trusted authors publish comments immediately; comments support reports, blocking by comment target, post-author notifications, own-comment statuses/deletion and export/erasure. **P2-5** adds `SUPPORT`/`PAW` reactions on published posts and comments: one reaction per user per target, set/switch/remove with aggregated counts that exclude block-hidden authors, per-user rate limit, no pre-moderation/notifications, export of own reactions and erasure cleanup. **P2-8** adds up to 4 private AV-scanned/EXIF-stripped photos per community post (`community_post_photos`, `V27`, `upload-user` rate limit): signed URLs in published feed / own list / moderation previews, pending-or-trusted-while-trusted appends, author deletion, quarantine under `community_post_id`, export `communityPostPhotos` and erasure/delete cleanup. **P2-9** adds Instagram-like author profiles and follows (`V28`, unique @username/display name/bio, private AV-scanned avatars, public profile + published post grid, follow/unfollow, `feed=for-you` with FOLLOWING/CITY_RECOMMENDED sources and reserved PROMOTED for future ads, mutual block hiding, export/erasure) while moderation queues stay anonymous. **P2-10** adds up to 2 private AV-scanned/EXIF-stripped photos per community comment (`community_comment_photos`, `V29`, `upload-user` rate limit): signed URLs in public comments (published only), own comment list and moderation previews, pending-or-trusted-while-trusted appends, author deletion, quarantine under `community_comment_id`, export `communityCommentPhotos`, post-delete cascade and erasure cleanup. **P2-11** adds public `author` summaries (username/display name/avatar/trusted badge) to published place reviews, place comments, publicly readable lost-pet reports and opt-in public dog cards, linking to `/u/{username}`; hidden/disabled/deleted profiles yield `author:null` (neutral fallback) and moderation queues stay anonymous. Still P2: follow notifications, place photos, reactions on other content types, comment threading/editing; separate groups/DMs remain out of scope. **P2-12** adds public paginated follower/following lists (`GET /api/v1/profiles/{username}/followers|following`, `/u/{username}/followers|following`) with visible public accounts only, viewer `following`/`self` flags, and inline follow/unfollow. Guest-visible content is unaffected by blocks (no viewer identity). |

## Remaining open sub-questions (OPEN QUESTION)

Product direction is decided, but these operational details still need answers
before or during the relevant slice:

- **Email delivery (production):** production SMTP/email provider, sender
  domain and DNS setup, bounce/complaint handling and retention of delivery
  metadata. P0-1 implements configurable SMTP (`SPRING_MAIL_*`,
  `DOG_MAIL_FROM*`) with a transactional `email_outbox`, 24 h verification links
  and a 60 s resend cooldown; local development uses Mailpit (SMTP 1025, UI
  8025). Those technical defaults are configurable via env vars.
- **Moderation and admin panel (operational / P0-2 follow-ups):** who receives
  `ADMIN` (currently operational SQL only, separate from `MODERATOR`), whether
  the 24 h SLA is tracked/escalated automatically (currently only `slaDueAt`/
  `overdue` indicators and admin overview counts; escalation notifications are
  P1), final rejection reason vocabulary (technical default: SPAM, OFF_TOPIC,
  INACCURATE, PERSONAL_DATA, OFFENSIVE, DUPLICATE, OTHER), appeal window and
  decider (technical default: one appeal per publication within 14 days, decided
  by ADMIN), blocking scope (currently account-level block with session
  revocation; content takedown after reports is separate/not implemented) and
  audit log retention/export (currently append-only codes/ids kept indefinitely).
- **File security (P0-3 follow-ups):** production antivirus engine/host and
  signature-update monitoring, quarantine retention/auto-purge policy and whether
  admins may ever release a quarantined file (currently only purge); EXIF
  stripping details beyond the implemented lossless JPEG/PNG/WebP defaults
  (e.g. re-encoding/ICC retention choices), and a human media-moderation queue/scan
  policy for health documents beyond automated scanning and private storage.
- **Community comment photos (P2-10 follow-ups):** whether comment images need
  an additional human media-moderation step or image classification beyond
  comment moderation + AV; client-side thumbnails/compression/re-encoding
  (currently original sanitized bytes up to 10 MB are served via 5-minute signed
  URLs); adding photos from «Мои комментарии» to a pending comment after leaving
  the create form (now only at creation with retry there); replies/editing, alt
  text/order controls and per-photo reporting/takedown (reports/blocks target the
  whole comment); storage lifecycle for rejected comments (photos remain visible
  to their author until comment deletion/appeal); CDN/caching and retention
  policy for signed media URLs.
- **Community post photos (P2-8 follow-ups):** whether images need an additional
  human moderation step or image classification beyond post moderation + AV;
  client-side thumbnails/compression and re-encoding choices (currently original
  sanitized bytes, up to 10 MB each, are served via 5-minute signed URLs); adding
  photos from the «Мои публикации» UI for pending posts (now only at creation
  with retry on the success panel; pending posts can be deleted/re-posted);
  replies, editing, alt text/ordering controls and
  per-photo reporting/takedown (reports/blocks currently target the whole post);
  storage lifecycle for rejected posts (photos remain visible to their author
  until post deletion/appeal) and CDN/caching policy for signed media URLs.
  Comment photos were added separately in P2-10.
- **Account deletion/export (P0-4 follow-ups):** immediate deletion is the
  technical default (no 30-day recovery grace period); the exact legal
  retention list must be confirmed by the product owner/legal counsel. Currently
  only idempotent non-personal tombstone ids and anonymized audit/moderation
  rows (ids, action codes, timestamps) are kept; no background job reconciles
  orphaned S3 objects if deletion fails after commit.
- **Rate limiting/anti-spam (P0-5 follow-ups):** production thresholds per
  rule/user/IP are technical defaults (see below) and need product/security
  tuning; `DOG_RATE_LIMIT_PEPPER` must be a unique production secret. Currently
  PostgreSQL fixed windows (shared across instances, fail-closed) are used;
  CAPTCHA vs smarter throttling, device/fingerprint tooling, edge/CDN/WAF
  anti-bot rules, trusted reverse-proxy forwarded-header configuration and
  public read caching remain open. Existing pre-moderation/validation/unique
  constraints are the anti-spam baseline.
- **Maps (P1-1 follow-ups):** technical defaults now use Leaflet 1.9.4 with
  configurable OSM raster tiles and a Nominatim-compatible proxy (max 1 req/s
  upstream throttle, in-memory cache, identifying User-Agent, `ru`/`ru`). Before
  launch: verify OSM coverage/POI completeness for Новосибирск, review current
  OSM tile/Nominatim usage policies (best-effort, no SLA, ODbL attribution), set
  a real `DOG_GEOCODING_USER_AGENT` contact, and decide whether to self-host
  Nominatim/tiles or use a commercial OSM provider. Deferred: reverse geocoding,
  click-on-map pin, route deep-link template decision, geocoder cache shared
  across instances, map clustering and mobile SDK strategy.
- **Notifications (P1-3 follow-ups):** technical defaults implement VAPID Web
  Push + transactional email preferences per topic (reminders, lost pets and
  moderation on; community off). Production VAPID contact/subject
  (`DOG_PUSH_VAPID_SUBJECT`, currently a placeholder mailto), key rotation and
  SMTP/email provider, final default opt-in/consent wording, automatic SLA
  escalation notifications to moderators, city fan-out batching/queueing, quiet
  hours/digests and per-device subscription labels remain open.
- **Family access (P1-2 follow-ups):** technical defaults now implement
  owner-managed email invitations (7-day single-use hashed token through
  `email_outbox`) and roles `OWNER`/`FAMILY_ADMIN`/`MEMBER` with the matrix in
  the P1-2 section below. Open: member-initiated leave, ownership transfer,
  per-dog/shared subset permissions, role-change/removal notifications, family
  activity audit, including household memberships/shared dogs in JSON data
  export, and invitation return flow for brand-new users (currently they
  register, verify, onboard and reopen the email link; login return `next`
  redirect is supported for existing accounts).
- **Lost pets (P1-4 follow-ups):** technical defaults implement a one-time free
  +30-day extension, private report photos for `FOUND`/no-profile dogs only
  while pending (AV/EXIF checks + moderator preview; locked after approval),
  P0-2 complaints, author close after found and city-local `LOST_PETS`
  notifications. Open: whether extension should be repeatable/paid, photo
  replacement after publication, human media-moderation policy and radius/
  frequency targeting for nearby alerts (the app stores only profile city, not
  user coordinates, so no fabricated radius segmentation is applied).
- **Public cards (P1-5 follow-ups) and community (P2):** technical defaults now
  implement opt-in city-scoped card search, `PUBLIC_DOG_CARD` reports via the
  shared admin queue, immediate opt-out/block hiding and dedicated
  `public-dog-search`/`public-dog-card` rate limits. P2-1/P2-2 add user-level
  blocking across community posts, lost pets, place reviews and public dog cards
  (mutual hiding in feeds/details/review lists/directory/notifications,
  `/blocks`, export/erasure). Open: search ranking/fuzzy or full-text matching,
  geolocation-radius discovery, CAPTCHA/edge WAF/CDN bot rules and public-read
  caching, automatic unpublish/takedown or owner notification after a report,
  admin/support visibility of blocks and block reasons, follower/following list
  screens and follow notifications, guest-visible blocking and the remaining P2
  community features (place photos, reactions on other content; author links
  outside community were added in P2-11, comment photos in P2-10 and
  profiles/follows in P2-9). Public dog cards also expose the owner's public
  author summary (P2-11; hidden/disabled profile → `null`).
- **Trusted publishers and phone verification (P2-3 follow-ups):** technical
  defaults implement the trusted-publisher flag (manual ADMIN grant/revoke,
  automatic grant on email+phone verification, instant publication for
  community posts, lost pets, reviews and places, `auto_published` tracking,
  export/erasure). Open: real SMS fallback provider/credentials/sender name and
  cost policy for users without Telegram (P2-7 adds free Telegram-bot
  verification; the legacy email-code test mode is disabled by default),
  production Telegram bot token/webhook HTTPS hosting,
  change-phone UI/flow, per-content-type trust scope, appeal/rejection process
  for auto-published content, criteria/audit/transparency of manual grants,
  place comments moderation integration, post photo moderation/append rules
  (P2-8) and abuse monitoring for trusted
  accounts.
- **Pilot launch place import (P3-2 follow-ups):** technical defaults implement
  an ADMIN-only `POST /api/v1/admin/places/import` (source name 1..160 and
  source reference 1..500 without control characters; 1..100 rows reusing
  suggestion validation/category taxonomy; whole-batch atomic rejection with
  `validation_error`; exact duplicates skipped by launch city + category +
  trimmed case-insensitive name/address; transaction advisory lock; all rows
  created as PENDING suggestions + hidden NEEDS_REVIEW places attributed to the
  importing ADMIN in the single launch city Новосибирск) and the `/admin`
  «Импорт мест» panel; moderation queue views and public place detail expose
  `sourceName`/`sourceReference` with no importer identity. Open: which sources
  and datasets are actually permitted (OSM/ODbL attribution wording, partner
  terms/evidence of permission), who curates and spot-checks the real
  Novosibirsk dataset and how verification evidence is recorded, whether a
  future import should accept a city/district field (currently always the
  single launch city), whether a separate batch-history/undo or `PLACES_IMPORTED`
  audit action is needed beyond the existing `PLACE_APPROVED`/`PLACE_REJECTED`
  decisions, and provider-specific import adapters (the endpoint takes already
  prepared JSON rows; it does not fetch OSM or any external source).
- **Production readiness guard (P3-3 follow-ups):** technical defaults implement
  `SPRING_PROFILES_ACTIVE=prod` fail-fast validation (15 checks; only failed
  ids in the startup error), `GET /api/v1/admin/launch-readiness` and `/admin`
  «Готовность» without secret values, `.env.production.example` placeholders,
  `DOG_CORS_ALLOWED_ORIGINS`, and Springdoc disabled by default in `prod`.
  Open: actual secret-manager rollout and rotation runbook, real SMTP/provider
  and DNS/SPF/DKIM/DMARC checks, provider connectivity/delivery verification
  (the guard checks configuration shape only), frontend `NEXT_PUBLIC_*` build
  validation (outside backend), backup/restore and PITR drill, S3 lifecycle/ACL
  and orphan-object reconciliation, live ClamAV/signature monitoring, WAF/CDN
  policy and monitoring/alerting ownership.
- **Backup/restore drills (P3-4 follow-ups):** `scripts/ops/` implements
  repeatable local/staging drills against Docker Compose PostgreSQL + MinIO:
  PostgreSQL custom-format dump with `.sha256`/manifest (tables, extensions,
  Flyway version/count, anchor counts), restore into a temporary
  `doghood_restore_drill_*` database with schema/PostGIS verification and
  guaranteed cleanup; compose MinIO bucket tar with content fingerprint and
  temp-dir restore validation; tampered backups rejected; `backups/` ignored.
  Live check passed 35 assertions with zero leftover state. Open: production
  provider (managed PostgreSQL PITR + encrypted offsite backups, S3
  versioning/replication/lifecycle), RPO/RTO/retention tiers, KMS/secret-manager
  key ownership and encryption workflow, scheduling/alerting on backup and
  restore-drill failures, isolated-environment application smoke test, and
  orphan-object reconciliation after failed post-commit S3 deletions. The
  local MinIO filesystem tar is a drill tool only, not production backup.
- **Security/release audit (P3-5 follow-ups):** P3-5 adds baseline security
  headers to API responses (`SecurityConfig`: nosniff, frame deny, no-referrer,
  permissions policy, HSTS on secure requests) and Next.js responses
  (`next.config.ts`: nosniff, frame deny, strict-origin-when-cross-origin,
  permissions policy, COOP same-origin), tests and
  `docs/security-release-audit.md`. `npm audit` reported 0 vulnerabilities on
  406 dependencies (2026-12-26). Open: edge TLS/HSTS + trusted forwarded
  headers, nonce/hash-based CSP for Next.js/OSM/service worker, backend Maven
  SCA/SBOM and licence gate, admin 2FA/dual-control process, legal/privacy/
  retention/OSM attribution review, independent penetration test/IDOR retest,
  production-topology restore drill and monitoring alert ownership.
- **Community comments (P2-4 follow-ups):** technical defaults implement
  top-level comments on published community posts with pre-moderation, trusted
  instant publication, rejections/appeals, reports, blocking, post-author
  notifications, own statuses/deletion, admin visibility and export/erasure;
  photos (up to 2 per comment) were added in P2-10 and public author
  summaries/avatars in P2-9.
  Open: replies/threading, comment editing, direct post links/comment counts in
  the feed,
  post-author reply notifications for comments on comments (no threading yet),
  guest commenting (login required), comments on place reviews or other
  content types (separate future flow), automatic comment takedown after a
  resolved report (reports stay manual admin decisions), and rate-limit tuning
  for high-activity threads.
- **Community reactions (P2-5 follow-ups):** technical defaults implement two
  fixed reaction types (`SUPPORT`/`PAW`) on published posts and comments with
  one reaction per user/target, atomic upsert, idempotent remove, block-aware
  aggregated counts, `community-reaction-user` rate limit, export and erasure
  cleanup; guests see read-only counts. Open: reaction set/emoji design and
  whether more types are needed, reactions on lost pets/place reviews/places,
  reaction notifications or digests (none now), reaction-based sorting or
  popularity ranking, reactions from deleted/blocked accounts beyond current
  cleanup policies, spam/brigading detection on reactions, and rate-limit
  tuning for viral posts.

## Technical defaults that are not product decisions

The defaults below describe the current implementation until a P0/P1 slice
replaces them. They do not override the product decisions above.

### Slice 2 assumptions

- Sessions are opaque random tokens; only their SHA-256 hashes are stored.
- The browser keeps the bearer token in tab-scoped
  `sessionStorage["doghood-session-token"]` (no `localStorage`, cookie or
  analytics). It survives reloads/hard navigations in the same tab and is
  revalidated with `GET /api/v1/me`; logout, deletion and closing the tab clear
  it. A persistent cross-restart session would need an httpOnly-cookie decision.
- Logout revokes only the current session; there is no "log out everywhere" yet.
- The city list is four featured test cities by default with search across all
  cities of Russia; launch city Новосибирск is decided, implementation changes
  are pending.

### Slice 4 defaults

- A profile photo is private by default (`publicProfile=false`); only the owner
  can upload it and enable/disable the public card. Hidden, blocked-owner and
  missing cards all return `404 dog_not_found`. Decisions #11/#13 are
  implemented by P0-3 file security and P1-5 city-scoped opt-in discovery; the
  exposed public field set remains name/breed/sex/age/photo.
- Health records require a completed owner profile only for reminders (for the
  city time zone); health journal entries themselves are owner-only and private.
- Recurring reminder completion advances in the city time zone captured at
  creation, preserves local wall-clock time across DST and clamps month ends.
  The product may later choose a different missed-occurrence policy.

### Slice 5 defaults

- Nearby search defaults to a 5000 m radius; allowed ranges and paging limits
  are validation guards (radius 100–50000 m, limit 1–50, offset 0–10000).
  Attribute filters use AND semantics over a controlled vocabulary; a missing
  attribute means unknown, never "no".
- Search returns only `USER_SUBMITTED`, `BUSINESS_CLAIMED` and
  `MODERATOR_VERIFIED`. Only `MODERATOR_VERIFIED` with a non-null
  `lastVerifiedAt` is displayed as verified; demo rows are excluded from that
  claim by a database constraint.
- All place endpoints require bearer auth for now. Exact browser geolocation is
  opt-in per click and never stored server-side; the city center is only a
  fallback anchor. Decisions #1/#2/#14 set direction; implementation updates are
  scheduled in later slices.

### Slice 6 defaults

- City directory source: `hflabs/city` (<https://github.com/hflabs/city>,
  accessed 2026-12-22), based on the Wikipedia list of cities of Russia,
  licensed CC BY-SA 4.0. Region labels, coordinates and IANA time zones are
  normalized; 1116 cities are stored (empty city names resolved from the
  dataset's area/address fields; one subordinate settlement row excluded). The
  four featured test cities are Москва, Санкт-Петербург, Новосибирск and
  Красноярск; decision #1 selects Новосибирск as the launch city.
- `GET /api/v1/cities` defaults to featured cities only; `q` max 80 chars and
  `limit` 1..50 are validation guards. `PATCH /api/v1/me/city` changes only the
  city.
- Place suggestions require a completed owner profile city and are bound to the
  city current at submission. Approving publishes `MODERATOR_VERIFIED` with
  `lastVerifiedAt=now`; rejecting keeps the card hidden. Decision #4 adds 24h
  SLA, rejection reasons and appeals in P0.
- Reviews require a published non-demo place, one per user per place, rating
  1..5 and trimmed text 10..2000 chars. New reviews are `NEEDS_REVIEW` until a
  moderator publishes or rejects them; averages use only published reviews and
  are rounded to one decimal. Missing pagination defaults to limit 10.
- Roles `USER`/`MODERATOR`/`ADMIN` are stored in the database; registration
  always creates `USER`; moderation endpoints require `MODERATOR` or `ADMIN`.
  Role management is operational only until the P0 admin panel is built.
- Generic reports (`POST /api/v1/reports`) were added later in P0-2; public reading
  and rate limits were added later in P0-5; place photos remain P2 (place
  comments were added later in P2-6).

### Slice 7 defaults

- Lost-pet writes/own lists require a bearer token; reports are bound to the
  author's profile city (`400 profile_city_required` without a completed city
  profile). The feed shows only active, non-expired reports of the requested
  city (profile city fallback for authenticated callers; `cityId` required for
  guests since P0-5). Public detail is readable without login (P0-5) while
  `ACTIVE`, `CLOSED` or effectively `EXPIRED`, and hidden
  (`404 lost_pet_report_not_found`) for `NEEDS_REVIEW`/`REJECTED`.
- `approxLat`/`approxLon` are optional and sent as a pair. The browser rounds
  geolocation-derived values and the server rounds any supplied values to two
  decimals (roughly 1 km); a database constraint rejects finer coordinates.
  No exact location is stored.
- `dogId` is optional only for `LOST` reports and must reference the author's
  own dog (`404 dog_not_found` otherwise); `FOUND` with `dogId` is rejected
  (`400 validation_error`). Linked dogs show only name, breed, sex and a
  5-minute signed photo URL; deleting the dog keeps `petName` with `dog=null`.
- Lifecycle: created `NEEDS_REVIEW` → moderator `ACTIVE` (`publishedAt=now`,
  `expiresAt=now + 30 days`, configurable 1..365 via
  `DOG_LOST_PETS_EXPIRY_DAYS`) or `REJECTED`; author `CLOSED` while active;
  effective `EXPIRED` after expiry. Decision #17 adds +30-day extension, found-dog
  photos, nearby notifications and reports in P1.

### Slice 8 defaults

- Chosen flow #3: local groups/feed, implemented as one city-local text feed.
  Community writes and own lists require a bearer token; feed/create require a
  completed profile city (P0-5 later allowed anonymous public reads with an
  explicit `cityId`); `GET .../mine` works without a city. Posts are created
  `NEEDS_REVIEW` → moderator `PUBLISHED` (`publishedAt=moderatedAt=now`) or
  `REJECTED`; repeated decisions return `409 moderation_conflict`; audits are
  `COMMUNITY_POST_PUBLISHED`/`COMMUNITY_POST_REJECTED`. Post bodies are plain
  text, trimmed 10–2000 chars; no editing.
- Feed returns only `PUBLISHED` posts of the caller's city, newest publication
  first; `limit` defaults to 20 (1..50) and `offset` 0..10000 (invalid →
  `400 invalid_filter`). Author-only delete works in any status; missing and
  foreign posts return the same `404 post_not_found`; deleting removes the post
  from the feed and moderation queue.
- Since P2-9, community posts/comments expose a public author summary
  (username/display name/signed avatar/trusted badge) linking to `/u/{username}`;
  moderation/admin queues stay anonymous, and legacy missing summaries fall back
  to the neutral label “Пользователь Doghood”. Decision #18: reports (P0-2),
  notifications (P1-3), P2-1/P2-2 user-level blocking, comments, reactions,
  post photos, author profiles/follows/personal feed and comment photos are
  implemented (P2-10 adds up to 2 per comment), author links outside community
  were added in P2-11, follower/following lists in P2-12 and moderated place
  photos in P2-13; follow notifications and ads remain open P2; separate
  groups/DMs are not needed.

### P0-1 email confirmation defaults

- `V11__email_verification.sql` adds `app_users.email_verified_at`,
  `email_verification_tokens` (SHA-256 token hash, created/expires/used
  timestamps, cascade on user delete) and `email_outbox` (recipient, subject,
  body, attempts, last_attempt_at, sent_at).
- `POST /api/v1/auth/register` creates the user unverified and returns
  `201 {email, verificationSent:true}` with no token/session; the owner profile
  is created as before. Duplicate email stays `409 email_already_used`.
  `POST /api/v1/auth/login` checks the password first (`401
  invalid_credentials`), then rejects unverified accounts with `403
  email_not_verified`; no session is issued. Session lookup also rejects
  unverified users.
- Each registration queues one verification email in the same transaction:
  raw token = 32 random bytes (base64url), only its SHA-256 hex hash is stored,
  link = `DOG_AUTH_VERIFICATION_URL_BASE?token=<raw>` (default
  `http://localhost:3000/verify-email`), TTL `DOG_AUTH_VERIFICATION_TTL`
  (default 24 h). `POST /api/v1/auth/verify-email {token}` marks the token used
  and the user verified (`emailVerified=true`) and returns a normal
  `AuthResponse` session; invalid, used or expired tokens return `400
  invalid_verification_token` (blank/overlong token `400 validation_error`).
  Confirming marks the token used and the account verified in one transaction.
- `POST /api/v1/auth/resend-verification {email}` returns the same
  `202 {status:"accepted"}` for any valid email format (unknown, already
  verified and within the 60 s cooldown all send nothing). After the cooldown
  (`DOG_AUTH_RESEND_COOLDOWN`), an existing unverified account gets a fresh
  token and earlier unused tokens are invalidated on issue.
- Delivery is asynchronous via the transactional outbox: the dispatcher runs
  every 5 s (`DOG_EMAIL_DISPATCH_INTERVAL_MS`) after a 3 s initial delay,
  attempts at most 20 pending rows per run, retries failed sends up to 5
  attempts and clears `body_text` after a successful send. Recipients, tokens
  and bodies are never logged. `/actuator/health` excludes the mail indicator
  by default (`DOG_HEALTH_MAIL_ENABLED=false`) so an SMTP outage does not fail
  liveness.
- Frontend: `/register` redirects to `/verify-email?email=...&sent=1`; the
  pending card has resend with disabled/loading/error/retry and generic success
  states; `?token=` verifies once on mount (guarded against repeated effects)
  and continues to `/onboarding` or `/profile`, with loading/error/request-new-
  link states; `/verify-email` without parameters shows an email form with
  client-side blank validation and generic feedback; `/login` shows an
  unverified hint + resend link only for `email_not_verified`. The push offer is
  not part of P0-1 (P1).
- Tests: `EmailVerificationIntegrationTest` (registration/verify/invalid/expiry,
  resend/cooldown/invalidation, outbox retry/cap) and
  `tests/email-verification.spec.ts` plus updated onboarding/dogs Playwright
  flows using explicit API mocks.

### P0-2 moderation/admin defaults

- `V12__moderation_admin.sql` adds `rejection_reason`/`rejection_comment` to
  `place_suggestions`, `place_reviews`, `lost_pet_reports`, `community_posts`
  (rejected state requires a reason; comment 3..500 trimmed chars when set),
  `moderation_appeals` (unique per publication, statuses `SUBMITTED`/`UPHELD`/
  `OVERTURNED`, decision note 3..500), `content_reports` (`OPEN`/`RESOLVED`/
  `DISMISSED`, unique per reporter+target, `OTHER` requires a comment),
  `app_users.blocked_at/blocked_by/block_reason` with a consistency check,
  and `moderation_actions.details` (structured codes/ids, max 500).
- Rejection reasons are a controlled enum (`ModerationRejectionReason`: SPAM,
  OFF_TOPIC, INACCURATE, PERSONAL_DATA, OFFENSIVE, DUPLICATE, OTHER). Every
  moderation reject endpoint accepts `{reason, comment?}`; reason is required
  (`400 validation_error` if missing/blank; invalid enum `400 invalid_request`).
  Reason and comment are returned in author own-list responses
  (`rejectionReason`, `rejectionComment`); no other user sees them. Audit
  `details` stores only `reason=<REASON>`.
- SLA: `doghood.moderation.sla-hours` (`DOG_MODERATION_SLA_HOURS`, default 24,
  1..168). Queue items and admin publications include `slaDueAt` and `overdue`;
  admin overview reports pending/overdue totals. No scheduler/escalation
  notification is sent (P1). Queue ordering stays oldest-first.
- Appeals: `POST /api/v1/appeals` (author only; one appeal ever per publication;
  rejected publications only; text trimmed 10..1000; window
  `doghood.moderation.appeal-window-days` = `DOG_MODERATION_APPEAL_WINDOW_DAYS`,
  default 14, 1..90 from `moderatedAt`). Foreign/unknown targets return the same
  `404 appeal_target_not_found`; non-rejected `409 appeal_not_allowed`; expired
  `409 appeal_window_expired`; duplicate `409 appeal_already_exists`. `GET
  /api/v1/appeals/mine` returns own appeals incl. decision note. `ADMIN` decides
  via `POST /api/v1/admin/appeals/{id}/uphold` or `/overturn` (optional note
  3..500). Overturn publishes via owning service: place suggestion → `APPROVED`
  and place `MODERATOR_VERIFIED` with `lastVerifiedAt=now`; review → `PUBLISHED`;
  lost-pet report → `ACTIVE` with new `expiresAt = now + lost-pets.expiry-days`;
  community post → `PUBLISHED` with `publishedAt=now`. Decisions are final
  (`409 appeal_conflict`); audit action `*_APPEAL_UPHELD/OVERTURNED`, `details =
  appealId=<id>`.
- Reports: `POST /api/v1/reports` on published reviews, publicly readable
  lost-pet reports and published community posts only; reasons SPAM, OFF_TOPIC,
  INACCURATE, PERSONAL_DATA, OFFENSIVE, OTHER (comment required for OTHER,
  optional 3..500 otherwise); cannot report own content (`400
  report_own_content`); hidden/missing targets `404 report_target_not_found`;
  one report per reporter+target (`409 report_already_exists`). Reporter identity
  is not exposed in the report response. Admin list shows target preview/author
  email/reporter email; resolve/dismiss (optional note 3..500) closes the report
  and audits `REPORT_RESOLVED`/`REPORT_DISMISSED` (`targetType=CONTENT_REPORT`);
  closing a report does not change the publication.
- Users/blocks: `GET /api/v1/admin/users` uses escaped `ILIKE` email search
  (`q` max 120), status and role filters, limit 1..50 / offset 0..10000. Role
  change allows only `USER`↔`MODERATOR` on non-ADMIN accounts other than self
  (same role or protected target `409 admin_conflict`; requesting `ADMIN`
  `400 validation_error`). Block requires trimmed reason 3..500, sets
  `enabled=false`, records actor/time/reason and revokes all sessions; a blocked
  account's existing tokens fail (`401`) and login with the correct password
  returns `403 account_blocked` (wrong password remains `401
  invalid_credentials`). Unblock clears block fields; old sessions stay revoked.
  `ADMIN` assignment remains SQL-only.
- Audit journal: `moderation_actions` keeps existing decision actions and adds
  `PLACE_/REVIEW_/LOST_PET_/COMMUNITY_POST_APPEAL_UPHELD|OVERTURNED`,
  `USER_ROLE_CHANGED` (`details = USER->MODERATOR`), `USER_BLOCKED`,
  `USER_UNBLOCKED`, `REPORT_RESOLVED`, `REPORT_DISMISSED`; target types add
  `USER` and `CONTENT_REPORT`. Details never contain free-text notes, and no
  request bodies/tokens/passwords are logged. `GET /api/v1/admin/audit` is
  ADMIN-only, newest first.
- Admin API/read model: `/api/v1/admin/**` requires `ADMIN` in Spring Security;
  cross-table admin reads live in `AdminReadRepository`, writes go through
  owning services (`ModerationService`, `AppealService`, `ReportService`,
  `AdminUserService`). `GET /api/v1/admin/publications` unifies all four
  publication types with `state=PENDING|PUBLISHED|REJECTED`, raw status, title,
  preview, author email, rejection fields and SLA. Pending items are decided via
  existing `/api/v1/moderation/.../approve|reject` endpoints. No published-content
  takedown action was added.
- Frontend: `/moderation` shows SLA due/overdue text and an inline reject form
  with required reason + optional comment. Author lists show rejection
  reason/comment + a single appeal form or appeal status; published reviews,
  lost-pet cards and community feed posts show a report form for other users'
  content. `/admin` (ADMIN-only, linked from `/profile`) has overview stats and
  tabs Жалобы / Апелляции / Публикации / Пользователи / Журнал with pagination,
  filters, inline actions and loading/empty/error/success/disabled states.
- Tests: `ModerationAdminIntegrationTest` (2 end-to-end integration tests) plus
  updated existing moderation tests for required rejection bodies; Playwright
  `tests/admin.spec.ts` (4 scenarios) plus updated `moderation.spec.ts`,
  `community.spec.ts` and other flows.

### P0-3 file security defaults

- **Upload pipeline:** after ownership and 10 MB/empty checks, the file signature
  identifies JPEG/PNG/WebP/PDF (client MIME/filename are ignored). Profile photos
  accept images only; health attachments also accept PDF. Raw bytes are scanned
  by antivirus before any metadata transformation; only clean uploads reach
  sanitization and storage. Scanner unavailable → `503 file_scan_unavailable`,
  no storage/DB rows. Infected → `422 file_infected`; the raw object is isolated
  under `quarantine/<uuid>.<ext>` in the same private bucket with a
  `quarantined_files` row (no original filename, no download URL) and never
  becomes an `attachments` row. The infected rejection never echoes filename or
  signature.
- **ClamAV:** mode `clamav` (default) speaks TCP INSTREAM (`zINSTREAM\0`,
  length-prefixed chunks, zero terminator; `stream: OK` /
  `stream: <signature> FOUND`). Any error/timeout/EOF/malformed reply fails
  closed. Configure `DOG_FILES_ANTIVIRUS_MODE=clamav|disabled` (`disabled` only
  for tests/diagnostics), `DOG_FILES_ANTIVIRUS_CLAMAV_HOST` (localhost),
  `DOG_FILES_ANTIVIRUS_CLAMAV_PORT` (3310), connect/read timeouts
  (`DOG_FILES_ANTIVIRUS_CONNECT_TIMEOUT=PT3S`,
  `DOG_FILES_ANTIVIRUS_READ_TIMEOUT=PT10S`). Local Compose runs
  `clamav/clamav:stable-debian` on 3310; production needs an HA/updated ClamAV
  endpoint or provider.
- **Metadata stripping:** JPEG parser walks markers/scan data losslessly, keeps
  only standard `JFIF` APP0, drops all other APPn (EXIF/XMP/IPTC/ICC/vendor) and
  COM segments, rejects malformed/truncated/no-SOS files, ignores trailing bytes
  after EOI. PNG validates CRCs and requires IHDR/IDAT/IEND; keeps only safe
  color/transparency ancillary chunks (`tRNS`, `gAMA`, `cHRM`, `sRGB`, `iCCP`,
  `sBIT`, `bKGD`, `pHYs`, `sPLT`), drops `eXIf`, `tEXt`, `zTXt`, `iTXt`,
  `tIME` and unknown ancillary chunks/trailing bytes. WebP validates RIFF/chunks,
  requires a VP8/VP8L/ANMF image chunk, removes `EXIF`, `XMP ` and `ICCP` chunks,
  clears matching `VP8X` flags and rewrites RIFF/chunk sizes (trailing bytes
  removed). PDFs are checked for `%PDF-` and kept byte-for-byte (no image EXIF;
  signed medical PDFs not rewritten) but still scanned and stored privately.
  Structurally invalid images → `400 invalid_file`; no storage/DB rows.
- **Persistence/audit:** `V13__file_security.sql` adds
  `attachments.antivirus_checked_at` and `attachments.metadata_stripped` (stored
  size is the sanitized size; original filename/size not retained), creates
  `quarantined_files` (owner/dog/mime/size/signature/status `QUARANTINED`/
  `PURGED`, purged_by/at) and extends audit with `QUARANTINE_PURGED` /
  `QUARANTINE_FILE`. `S3StorageService` retries transient `SdkException`s on
  bucket/put calls (3 attempts).
- **Quarantine admin API/UI:** `GET /api/v1/admin/quarantine?status=
  QUARANTINED|PURGED|ALL&limit=&offset=` (ADMIN only, default QUARANTINED) returns
  metadata + owner/purger emails and never a storage key or download URL;
  `POST /api/v1/admin/quarantine/{id}/purge` marks `PURGED`, deletes the private
  object after commit, writes `QUARANTINE_PURGED` audit and returns `409
  quarantine_conflict` on repeat (`404 quarantine_file_not_found` for unknown).
  `/api/v1/admin/overview` adds `quarantinedFiles`. Deleting a dog cascades its
  quarantine rows and deletes quarantined objects after commit. If quarantine
  storage/DB fails, the infected upload is still rejected (never accepted).
- **Tests/live:** `FileMetadataSanitizerTest` (7), `ClamAvAntivirusScannerTest`
  (5, fake INSTREAM daemon, timeouts/errors), `FileSecurityIntegrationTest` (3,
  Testcontainers Postgres+MinIO with stub scanner: strip, infected/quarantine/
  purge/audit/dog-cascade, outage/damaged input), plus existing upload tests
  running with `doghood.files.antivirus.mode=disabled` and valid image fixtures.
  Live check ran real backend + PostgreSQL + MinIO + ClamAV: 77 assertions
  (clean JPEG/PNG/WebP metadata stripped, PDF unchanged, EICAR-in-PDF detected
  and purged, broken JPEG rejected, ClamAV stop → 503 then restart → recovery,
  no PII/tokens/EICAR/secrets in backend logs).

### P0-4 account deletion and data export defaults

- **Immediate deletion (technical default, no grace period):**
  `POST /api/v1/me/delete` requires an authenticated session and
  `{password, confirmation}`. `confirmation` must equal `УДАЛИТЬ` after trimming;
  blank fields → `400 validation_error`, wrong phrase → `400
  confirmation_mismatch`, wrong password → `403 invalid_password`, unauthenticated
  → `401`. The password is re-verified and the account is processed under a
  pessimistic row lock (`findByIdForUpdate`). Success returns `204`; sessions and
  tokens are revoked immediately and no recovery window exists yet.
- **Erased owned data:** owner profile, auth sessions, verification tokens, dogs
  (cascading attachments, health events, reminders/completion history), owned
  attachments and quarantine rows, place suggestions (and the generated place
  cards only while no other owner has reviewed them; a card reviewed by other
  users stays as shared non-personal data while the suggestion row is removed),
  own reviews, lost-pet reports, community posts, own appeals, own reports, and
  `email_outbox` rows whose recipient email matches. Private S3 objects for
  owned attachments and quarantined uploads are enumerated before deletion and
  removed after commit through the retrying `deleteQuietly` helper (failures are
  logged without PII; an orphan-reconciliation job is an operational follow-up).
- **Tombstone / retained anonymized data:** the `app_users` row is not
  hard-deleted; it becomes a non-personal tombstone with the same id, email
  `deleted+<uuid>@deleted.invalid`, a random unguessable BCrypt hash, role
  `USER`, `enabled=false`, `deleted_at`, and block fields pointing to
  `account_deleted`. This preserves foreign keys for other users' reports/posts
  and moderation history while making login/session use impossible; the original
  email is freed for a fresh registration. `V14__account_lifecycle.sql` adds
  `app_users.deleted_at` with `deleted` consistency/email checks, an active
  account index and extends `moderation_actions.action` with
  `ACCOUNT_DELETED` (details `NULL`, target `USER` with the same id, no email).
  Admin projections (`AdminReadRepository` and blocked-by lookups) replace
  tombstoned emails with `NULL`, exclude tombstones from user search/list and
  blocked counters, and reject role/block changes on deleted targets as
  `409 admin_conflict`.
- **Export:** `GET /api/v1/me/export` returns `200 application/json`,
  `Content-Disposition: attachment; filename="doghood-export-YYYY-MM-DD.json"`
  (UTC date), `Cache-Control: no-store`, `Pragma: no-cache`; CORS exposes
  `Content-Disposition`. `exportVersion: 1`, `generatedAt`, `notice`, `account`
  (id, email, role, emailVerified, createdAt, onboardingCompleted, locale,
  city), `dogs`, `attachments` (id, dogId, purpose, mimeType, sizeBytes,
  metadataStripped, createdAt, antivirusCheckedAt, `downloadUrl`,
  `downloadUrlExpiresAt`; no storage key field), `healthEvents`, `reminders`
  with `history`, `placeSuggestions`, `placeReviews`, `lostPetReports`,
  `communityPosts`, `appeals`, `reportsSubmitted`. Attachment links are
  presigned GET URLs valid for `DOG_ACCOUNT_EXPORT_FILE_LINK_TTL` (default
  `PT1H`, enforced 5 minutes..24 hours). Passwords/hashes, sessions, tokens,
  other users' data/emails, storage keys as fields, quarantine rows and
  quarantined uploads are never included. Exporting a tombstoned account is
  impossible (no valid session); all reads are owner-scoped through
  `AccountExportRepository`.
- **V14 migration:** `V14__account_lifecycle.sql` adds `deleted_at` and its
  checks/index, and the `ACCOUNT_DELETED` audit action.
- **Frontend:** `/profile` adds an «Экспорт данных» card (authenticated fetch,
  blob download, success notice, error alert, disabled/loading state) and an
  «Удаление аккаунта» danger zone (current password + `УДАЛИТЬ`, client
  validation, server errors, cancel, disabled state). After a successful delete
  the auth store clears the in-memory token/profile, the page shows «Аккаунт
  удалён» with a link to registration, and no session data remains in memory.
- **Tests/live:** `AccountLifecycleIntegrationTest` (3 tests: export
  coverage/headers/temp links/secrets; deletion validation, tombstone, S3
  attachment + quarantine object cleanup, audit/admin hiding, freed email reuse;
  shared place preservation). Full `mvnw verify` passes 51 tests. Playwright
  `tests/account.spec.ts` covers export retry/download and deletion validation/
  server error/cancel/success on mobile and desktop; full suite passes 72 tests.
  Live check ran real backend + PostgreSQL + MinIO + ClamAV: 163 assertions
  (full footprint export, temporary links, invalid deletes, tombstone, MinIO
  object removal, admin/audit hiding, email reuse, clean logs).
- **Open:** 30-day grace/recovery period vs immediate deletion, exact legal
  retention list, orphan-object reconciliation after failed post-commit S3
  deletes, deletion/audit export notifications, and whether anonymized
  moderation/audit history should ever be physically purged.

### P0-5 rate limiting, anti-spam and public read defaults

- **Engine/storage:** `V15__rate_limiting.sql` creates `rate_limit_buckets`
  (`bucket_key varchar(128) PK`, `window_start`, `counter`, `updated_at`).
  `RateLimitService` performs a single atomic fixed-window PostgreSQL upsert
  (`ON CONFLICT ... DO UPDATE ... RETURNING`), so limits are shared across
  instances. Identifiers are never stored raw: key is
  `<rule>:<scope>:<HMAC-SHA256(pepper, identifier)>` (max ~95 chars); callers
  normalize emails (trim/lowercase) and the service normalizes identifiers.
  Configure `DOG_RATE_LIMIT_ENABLED` (default true) and a unique
  `DOG_RATE_LIMIT_PEPPER` (dev default in `.env.example`). Each attempt is
  counted in its own `REQUIRES_NEW` transaction, so a failed validation or
  rolled-back business transaction cannot erase the attempt; blocked calls
  throw inside that transaction (counter stays at/over limit until reset).
  Expired buckets are pruned opportunistically (256th check) when
  `window_start` is older than 8 days (above max allowed window 7 days).
  DB errors fail closed. No rate-limit identifier/PII is logged.
- **429 contract:** `RateLimitedException` extends the unified API error:
  HTTP 429, `{code:"rate_limited", message:"Too many requests; please retry later"}`,
  headers `Retry-After` (ceil seconds until window reset, min 1),
  `X-RateLimit-Limit`, `X-RateLimit-Remaining: 0`, `X-RateLimit-Reset`
  (epoch seconds). Frontend maps the code to
  «Слишком много запросов. Попробуйте чуть позже.».
- **Default rules** (`DOG_RATE_LIMIT_<RULE>_LIMIT` / `_WINDOW`; limits 1..100000,
  windows positive ≤7 days): `register-ip` 10/PT1H, `register-email` 3/PT1H,
  `login-ip` 30/PT5M, `login-email` 10/PT15M, `resend-ip` 10/PT1H,
  `resend-email` 3/PT1H, `verify-ip` 60/PT15M, `public-read` 120/PT1M,
  `community-post-user` 10/PT1H, `lost-pet-user` 10/PT1H,
  `place-suggestion-user` 10/PT1H, `review-user` 10/PT1H, `report-user`
  20/PT1H, `appeal-user` 10/PT1H, `upload-user` 30/PT1H. Auth hooks are in
  `AuthController` (IP via `ClientIpResolver`: socket peer `getRemoteAddr()`;
  email normalized and checked as a second bucket; register/login/resend check
  IP then email, verify checks IP). Content hooks are at the start of owning
  services (`CommunityPostService.create`, `LostPetReportService.create`,
  `PlaceSuggestionService.create`, `ReviewService.create`, `ReportService.submit`,
  `AppealService.submit`, `AttachmentService.store` for photo + health uploads)
  before business validation/moderation. Login/resend/register successful and
  failed attempts count; existing generic responses/cooldowns stay.
- **Public read scope:** `SecurityConfig` keeps POST/PUT/PATCH/DELETE and private
  GET routes authenticated; explicit GET `permitAll` allowlist:
  `/api/v1/cities`, `/api/v1/places/categories`, `/api/v1/places/nearby`,
  `/api/v1/places/*`, `/api/v1/places/*/reviews`, `/api/v1/public/dogs/*`,
  `/api/v1/community/posts`, `/api/v1/lost-pet-reports`,
  `/api/v1/lost-pet-reports/*` — with explicit earlier authenticated matchers
  for `/api/v1/community/posts/mine`, `/api/v1/lost-pet-reports/mine` and
  `/api/v1/places/suggestions`. `PublicReadRateLimitInterceptor` (registered for
  `/api/v1/**` MVC paths) enforces `public-read` on GET allowlist paths
  (including invalid UUID probes) keyed by authenticated `user:<id>` or
  anonymous `ip:<hmac>`; `/places/suggestions`, `/mine`, `/reviews/me` are
  excluded and remain private. Community and lost-pet feed services accept
  nullable `AuthenticatedUser` plus optional `cityId`; anonymous without
  `cityId` gets `400 city_required`, malformed/unknown `cityId` gets
  `400 invalid_filter`; authenticated without `cityId` keeps profile-city
  fallback; passing `cityId` reads that city's public feed. Only `PUBLISHED`
  posts, `ACTIVE` non-expired reports in feeds, publicly readable report detail
  (active/closed/expired), published reviews with `PlaceReviewPageResponse`
  (no account id/email; public `author` summaries added later in P2-11),
  published non-demo places and opt-in public dog cards are returned;
  pending/rejected/hidden return the same 404 as missing. Dog public card no
  longer requires a principal; `PublicDogResponse` initially had
  name/breed/sex/age/photo only (P2-11 later adds the public `author` summary).
  No private responses gained anonymous access.
- **Frontend:** public pages `/map`, `/places/{id}`, `/community`, `/lost-pets`,
  `/dogs` and `/dogs/{id}` no longer gate on login. P1-5 keeps these guest
  flows and adds the `/dogs` directory. New `PublicCityChooser` + nullable-token
  `CityPicker` fetch public cities; `/map`, `/community`, `/lost-pets` use
  profile city for signed-in users and guest-selected city for anonymous
  visitors, sending `cityId` to public feed/search calls. Guests see login CTAs
  instead of create/report/review/appeal/close controls and no "my" sections;
  `/places/{id}` shows public reviews and a login block for own review;
  `/dogs/{id}` loads anonymous and shows generic unavailable state on
  hidden/missing. `/community/new`, `/lost-pets/new`, `/places/suggest` retain
  login gates. `api.ts` adds `city_required` and `rate_limited` messages and
  optional tokens/cityId on public reads.
- **Tests/live:** `RateLimitIntegrationTest` (7 Testcontainers Postgres tests
  with low per-test limits: register IP/email + hashed keys, login email limiter
  + Retry-After/reset, login IP per different emails, resend/verify limits,
  public-read IP/user buckets + private bypass, all content rules per user/action,
  upload limit before validation). `PublicReadIntegrationTest` (4 tests:
  anonymous categories/nearby/detail/reviews/pending hiding + write 401s;
  opt-in dog card anonymous hidden/visible/hidden again + private 401s;
  city-required/invalid filters, city isolation for community + lost-pet feeds,
  pending hiding, detail 404s, private writes; full private GET/POST matrix +
  invalid bearer). Existing tests that call public GET endpoints were updated
  to new 200/400/404 expectations; existing integration tests set
  `doghood.rate-limit.enabled=false` to avoid cross-test quotas;
  `LostPetReportsIntegrationTest` now starts its own MinIO container like the
  other upload tests (removes local-compose dependency). Full `./mvnw -B verify`
  passed **62 tests, 0 failures**. Playwright `tests/public-read.spec.ts` (3:
  guest city feeds with write controls hidden, 429 localized error/retry, guest
  dog card public/hidden) plus updated `community/lost-pets/places/shell` specs
  passed **78 tests** on mobile+desktop; lint/typecheck/build 0.
- **Live:** real backend + PostgreSQL V15 + MinIO + ClamAV, explicit small P0-5
  env thresholds (`REGISTER_IP_LIMIT=6`, `REGISTER_EMAIL_LIMIT=1`,
  `LOGIN_EMAIL_LIMIT=3`, `LOGIN_IP_LIMIT=20`, `VERIFY_IP_LIMIT=20`,
  `PUBLIC_READ_LIMIT=25`, content limits 1–2, `REVIEW_USER_LIMIT=1`,
  `REPORT_USER_LIMIT=1`, `APPEAL_USER_LIMIT=1`, pepper
  `live-check-rate-limit-pepper`, notifications scheduling off, demo fixtures
  off) passed **177 assertions**: content-limit 429s for post/lost/suggestion/
  review/report/appeal, all public read flows + `city_required`/`invalid_filter`,
  pending/hidden isolation and no account ids/emails (public `author` summaries
  were added later in P2-9/P2-11), 401 on private endpoints and
  anonymous writes, public-read IP bucket exhaustion (25) while authenticated
  user bucket still works, login-email 429 + another account ok, register
  email/IP 429s, bucket keys only rule/scope/HMAC hex (no emails/ids/IPs),
  clean backend logs (no emails/tokens/passwords). Synthetic rows/rate buckets
  cleaned (`CLEANUP_LEFT=0`, `BUCKETS_LEFT=0`), backend stopped, port 8080 free.
- **Open:** production threshold values and per-endpoint tuning, CAPTCHA or
  smarter spam scoring/device checks, edge/CDN/WAF bot protection, trusted proxy
  forwarded headers (`server.forward-headers-strategy`) so socket IP reflects
  real clients behind a proxy, public read caching/CDN, and whether fixed
  windows should become sliding windows/Redis in a larger deployment.

### P1-1 maps and geocoder defaults

- **Policy research (2026-12-24):** OSM data is ODbL, requiring attribution and
  share-alike for derived databases. `tile.openstreetmap.org` is best-effort
  with no SLA; requires the exact HTTPS URL, visible attribution, accurate
  Referer/User-Agent, honoring HTTP cache (or ≥7-day cache), forbids bulk
  downloads/prefetch/offline and no-cache defaults. Public Nominatim allows max
  1 request/second per application, requires a valid identifying User-Agent,
  proxy + caching and attribution, forbids autocomplete, bulk/systematic
  queries and has no SLA; it is not suitable for guaranteed commercial scale.
  Technical default uses Leaflet 1.9.4 (BSD-2-Clause) and configurable public
  services; production should self-host or choose a commercial OSM provider
  after the pre-launch coverage/cost/licence check.
- **Backend (`com.doghood.geocoding`):** `GET /api/v1/geo/search?q=&cityId=`
  is a public GET (in `SecurityConfig` allowlist and public-read interceptor
  bucket). `q` is trimmed 3..160 chars, no ISO control chars; optional `cityId`
  must parse as UUID and exist (otherwise `400 invalid_filter`). With `cityId`
  the provider query is `<city name>, <q>`; without it the query is sent as-is.
  `NominatimGeocoder` calls `<base-url>/search` with
  `format=jsonv2&limit=<max-results>&countrycodes=<country-codes>&accept-language=<accept-language>&q=<encoded>`,
  configured `User-Agent`, `Accept: application/json`, `Accept-Language`,
  connect/request timeouts. Results map `display_name`, numeric `lat`/`lon`,
  skip malformed/out-of-range items, cap at `max-results`. A global
  synchronized slot enforces `min-interval` (default `PT1S`, max 10s); waits up
  to 1.5s are allowed, longer waits fail fast with `503 geocoding_unavailable`.
  Results including `[]` are cached in memory (`PT24H` default, bounded ~1000
  entries, normalized city+query key, per-instance, reset on restart).
  Non-200, timeout, malformed JSON or non-array fail closed to generic
  `503 geocoding_unavailable`; queries/upstream bodies are never logged or
  echoed. `DOG_GEOCODING_ENABLED=false` returns `503` without upstream calls.
  Env: `DOG_GEOCODING_BASE_URL` (default `https://nominatim.openstreetmap.org`),
  `DOG_GEOCODING_USER_AGENT` (must name Doghood + real contact before launch),
  `DOG_GEOCODING_CONNECT_TIMEOUT` (`PT3S`), `DOG_GEOCODING_REQUEST_TIMEOUT`
  (`PT5S`), `DOG_GEOCODING_MIN_INTERVAL` (`PT1S`), `DOG_GEOCODING_CACHE_TTL`
  (`PT24H`), `DOG_GEOCODING_MAX_RESULTS` (`5`, 1..10),
  `DOG_GEOCODING_ACCEPT_LANGUAGE` (`ru`), `DOG_GEOCODING_COUNTRY_CODES` (`ru`).
- **Frontend:** Leaflet 1.9.4 / `@types/leaflet` 1.9.23 added. `DogMap.tsx`
  dynamically imports Leaflet in `useEffect` (SSR-safe), creates circles via
  `circleMarker` (no marker image assets), DOM-text tooltips/popups (no HTML
  injection from place/geocode text), `animate:false` view updates,
  `map.stop()/remove()` cleanup, `invalidateSize({animate:false})`; tile layer
  only if `NEXT_PUBLIC_MAP_TILE_URL` is non-empty (default public OSM URL;
  empty disables tiles for tests/offline); attribution control always shows
  `© OpenStreetMap contributors` with copyright link and meta link
  «Сообщить об ошибке на карте» (`fixthemap`). `/map` keeps public city chooser,
  geolocation and PostGIS search/filters, adds the map card once center/anchor
  exists (placeholder before) and the «Поиск по адресу» card: disabled input
  until city chosen, explicit submit only (no autocomplete), validation
  «минимум 3 символа», loading/error/empty/result states, up to 5 result
  buttons; selecting one sets anchor kind `address` (status text), runs the
  nearby place search from those coords and shows anchor + place markers.
  `api.searchAddress` adds optional token/cityId; `geocoding_unavailable`
  maps to a Russian error. `playwright.config.ts` sets
  `NEXT_PUBLIC_MAP_TILE_URL=""` in webServer env so tests never request OSM
  tiles; attribution/markers still render.
- **Tests/live:** `NominatimGeocoderTest` (4 unit tests with local HTTP stub:
  request params/User-Agent/Accept-Language, mapping + malformed item skipping,
  normalized cache reuse, throttle delay + busy rejection, upstream
  errors/malformed/timeout/disabled), `GeocodingIntegrationTest` (3
  Testcontainers Postgres + static stub: anonymous city prefix/headers/cache,
  invalid query/city matrix 400 without upstream, upstream 503/empty/POST 401/me
  401), `RateLimitIntegrationTest` verifies `/geo/search` shares public-read
  bucket (geocoding disabled for that test). Full `./mvnw -B verify` passed **69
  tests, 0 failures**. Playwright `tests/map.spec.ts` (2 scenarios ×2 projects:
  guest city selection, short-address validation with no geocode request,
  explicit address search/result choice/nearby coords/map attribution+markers
  and zero tile `<img>` elements with tiles disabled; unavailable + empty
  geocoder retry) and full suite passed **82 tests**; lint/typecheck/build 0.
  Live check real backend + PostgreSQL + local Node Nominatim-compatible stub
  with `DOG_GEOCODING_BASE_URL=http://localhost:18091`,
  `DOG_GEOCODING_USER_AGENT=DoghoodLiveCheck/1.0 (...)`,
  `DOG_GEOCODING_MIN_INTERVAL=PT1S`, cache `PT24H`: **40 assertions passed**
  (stub saw configured UA/format/limit/countrycodes/locale/q with city prefix;
  normalized repeat cached; second distinct request delayed ≥800ms; empty
  result; invalid q/city 400 without upstream; upstream 500/malformed generic
  503; POST 401; `/me` 401; backend logs without address queries/upstream body;
  buckets cleaned; backend stopped, ports 8080/18091 free; no external
  Nominatim call).
- **Open:** verify OSM coverage/POI completeness for Новосибирск before launch;
  recheck tile/Nominatim policies and choose self-hosted or commercial provider
  with SLA; set real contact in `DOG_GEOCODING_USER_AGENT`; reverse geocoding,
  click-on-map pin, route deep-link provider/template, shared geocoder cache,
  map clustering, tile caching proxy/CDN and mobile SDK strategy remain
  follow-ups.

### P1-2 family access defaults

- **Schema (`V16__household_access.sql`):** `household_members` (`id`, `owner_id`,
  `member_user_id`, `role` in `FAMILY_ADMIN`/`MEMBER`, `created_at`, `updated_at`,
  unique `(owner_id, member_user_id)`, `owner_id <> member_user_id`, index by
  member). `household_invitations` (`id`, `owner_id`, normalized lowercase
  `invitee_email` max 320, role, unique `token_hash` SHA-256, status
  `PENDING`/`ACCEPTED`/`DECLINED`/`REVOKED`/`EXPIRED`, `created_at`, `expires_at`,
  `responded_at` with pending↔responded consistency, partial unique pending
  `(owner_id, invitee_email)`). Owner is implicit (`dogs.owner_id`), not a member
  row; a user may own a household and belong to several others.
- **Role matrix:** OWNER = all dog/photo/health/reminder/visibility/delete/
  lost-pet-link/household actions. FAMILY_ADMIN = read all shared data + edit
  dog profile, upload/remove photo, create/delete health events/attachments,
  create/complete/delete reminders; cannot visibility/delete/manage access.
  MEMBER = read shared dog/photo/health/attachments/reminders + complete
  reminders; all creates/edits/deletes/access management return `403 forbidden`.
  Any household role may link a shared dog in its own lost-pet report (the dog
  profile is not modified). Unknown/foreign dog → `404 dog_not_found`
  (IDOR protection); known shared dog with insufficient role → `403 {"code":
  "forbidden"}`.
- **`DogAccessService`:** central server access port; `DogAccess(id,name,
  ownerId,role,createdAt)`. `requireReadAccess` (owner or any member),
  `requireWriteAccess` (OWNER/FAMILY_ADMIN), `requireOwnerAccess` (OWNER),
  `findAccess`, `accessibleDogIds`, `listAccessibleDogs` (own + shared dogs,
  newest-first/name). `DogService` uses it for list/get/update/visibility/photo/
  delete and adds `accessRole` to `DogResponse`; `HealthService` uses write for
  create/delete and read for list; `ReminderService` uses write for create/delete,
  read for list dog, accessible list for all, and **read for complete** (MEMBER
  can complete), hiding foreign reminders as `reminder_not_found`;
  `LostPetReportService` allows any household role to link a shared dog in its
  own report (`requireReadAccess`);
  `AttachmentService` uses write for upload, read for downloads/health list, and
  dog-access filters for photos.
- **Attachment ownership:** family-admin uploads store
  `attachments.owner_id = dog.ownerId` and quarantine owner = dog owner (actor
  stays in health_events.created_by / reminder_completions.completed_by). Photo
  and health attachment reads check dog access, so all household roles can read
  signed URLs while outsiders get `404 attachment_not_found`; removing a dog /
  owner account deletes all household files.
- **Invitation API/config:** `GET /api/v1/household`; `POST /api/v1/household/
  invitations {email, role}` (owner of own household; email trimmed/lowercased
  and format/320 validated; role must be assignable; self/member/duplicate
  active pending/max 20 pending/max 20 members → `409 household_conflict`;
  invalid → `400 validation_error`; new `household-invite-user` rate-limit rule
  10/PT1H per owner). Random 32-byte token via `TokenService`, only SHA-256 hash
  stored, TTL `DOG_HOUSEHOLD_INVITE_TTL` default `PT168H` (max 30 days);
  email subject «Приглашение в семейный доступ Doghood» with inviter email,
  role label and `<DOG_HOUSEHOLD_INVITE_URL_BASE>?invite=<raw token>` (default
  `http://localhost:3000/family`) queued through `EmailOutboxService` in the
  same transaction; raw token never returned/logged. Expired pending invites
  are marked `EXPIRED` when listing/sending a new invite/inspecting; a new
  invite is allowed afterwards.
  `GET /api/v1/household/invitations/{token}` preview (ownerEmail/role/status/
  expiry), `POST .../accept` (returns shared household, creates member under
  pessimistic invitation lock), `POST .../decline` (`204`), `DELETE
  /api/v1/household/invitations/{id}` (owner-only revoke pending, `204`).
  Errors: `404 invitation_not_found`, `403 invitation_email_mismatch`, `409
  invitation_expired`, `409 invitation_conflict` (handled/not pending), `404
  household_member_not_found` for foreign/unknown member management. Overview
  returns `{members, invitations, sharedWithMe}`; `PATCH
  /api/v1/household/members/{userId}` changes `FAMILY_ADMIN`↔`MEMBER`, `DELETE`
  removes member; both scoped by caller owner id so members/admins get 404.
- **Account lifecycle:** `AccountErasureRepository` deletes household_members
  where owner or member = deleted user, and household_invitations where owner =
  user or invitee_email = user email; `email_outbox` cleanup by email already
  removes queued invites. Member deletion leaves owner's dog/attachments/health
  rows (actor ids tombstoned); owner deletion deletes dogs and links. Account
  export currently exports only owned dogs, not shared ones or household
  metadata (open follow-up).
- **Frontend:** `/family` Suspense page via `useSearchParams`; overview loads
  `GET /api/v1/household`; owner invite form (email + role), role toggle button,
  remove with confirm/cancel, pending invitation revoke, shared-with-me list;
  `/family?invite=<token>` guest card with login link carrying safe relative
  `next` (login page reads `window.location.search` next and redirects only
  `/`-prefixed paths not `//` or `/\`; register link does not yet preserve next)
  and register link; logged-in preview accept/decline with router.replace to
  `/family` and success notice; Russian messages for all household/invitation
  errors. `/profile` shows «Семья и доступ» link for every owner. Dog list shows
  role badges; dog detail shows family access note, hides discovery/photo/delete
  controls appropriately, hides profile form for MEMBER with read-only note;
  health hides create/delete and shows read-only note for MEMBER; reminders hide
  create/delete for MEMBER but keep completion button and all roles note.
- **Tests/live:** `HouseholdIntegrationTest` (4 Testcontainers Postgres+MinIO
  tests: invite email/outbox/token/accept + MEMBER read-only matrix + reminder
  completion + outsider isolation; FAMILY_ADMIN profile/photo/health/reminders +
  visibility/delete/access 403s + demote/promote + attachment read scoping;
  decline/revoke/expire/re-invite/remove owner-controlled flows; member/owner
  account deletion cleanup and shared-dog integrity). `RateLimitIntegrationTest`
  adds `household-invite-user` limiter test (limit 2 in test). Full backend
  `./mvnw -B verify` passed **74 tests**. Playwright `tests/family.spec.ts`
  (2 scenarios ×2: owner invites/changes role/removes/revokes; guest email link
  → login safe next → accept → shared dog read-only profile/health UI) and full
  suite **86 tests**; lint/typecheck/build 0. Live check with real backend +
  PostgreSQL V16 + MinIO + ClamAV passed **118 assertions** (invitation
  email/outbox link, SHA-256-only storage, TTL, validation/conflicts, correct
  invitee preview/accept/decline, overviews/roles, MEMBER read+complete vs 403
  writes, FAMILY_ADMIN edit/photo/health/reminders/attachment reads vs owner-only
  403s, demote/remove revocation, member account deletion preserving shared
  dog/photo/health rows, owner deletion removing dogs/files/links/tokens, clean
  backend logs; backend stopped, port 8080 free, rate buckets/rows cleaned).
- **Open:** member leave flow, ownership transfer, per-dog or partial sharing,
  role-change/removal notifications, family activity audit, household data +
  shared dogs in member export, next-redirect preservation through
  register/verify/onboarding for brand-new invitees, invite acceptance
  auto-login after email verification, and whether multiple households should
  get a switcher/labels in the UI.

### P1-3 notifications defaults

- **Schema:** `V17__notifications.sql` adds `notification_preferences` (user_id
  PK/FK, four topics × email/push), `push_subscriptions` (endpoint unique,
  p256dh/auth keys, timestamps) and `push_outbox` (payload varchar 4000, attempts
  >= 0, next_attempt_at) and `reminders.last_notified_due_at`.
- **Defaults:** `REMINDERS`, `LOST_PETS`, `MODERATION` email+push on;
  `COMMUNITY` email+push off. Verification, invitation and account-lifecycle
  emails bypass topic preferences. `GET /api/v1/notifications/settings` creates
  the default row on first read; `PATCH /api/v1/notifications/preferences`
  requires all four `{email,push}` objects (null/missing invalid).
- **Push security:** `POST /api/v1/notifications/push/subscriptions` requires
  HTTPS, port 443/default, no userinfo/fragment, host in
  `DOG_PUSH_ALLOWED_HOSTS` (default `.push.services.mozilla.com`,
  `fcm.googleapis.com`, `web.push.apple.com`, `.notify.windows.com`), valid
  65-byte uncompressed P-256 `p256dh` point and 16-byte `auth`. Invalid → `400
  invalid_push_subscription`; VAPID keys absent → `503 push_unavailable`; cap 10
  subscriptions/user → `409 push_subscription_limit`. Re-registering the same
  endpoint returns 200; transferring it to another account deletes the previous
  account's queued pushes. `DELETE` with `{endpoint}` removes only the caller's
  row; without endpoint removes all. Responses expose only id/timestamps. VAPID
  keys: base64url public (65-byte uncompressed) + private (32-byte scalar);
  mismatched/invalid pairs fail startup; private key/endpoint/auth secrets are
  never logged.
- **Web Push:** `WebPushCrypto` implements VAPID ES256 JWT (aud = endpoint
  origin, 12 h exp, `Authorization: vapid t=..., k=...`) and RFC 8291/8188
  `aes128gcm` (ephemeral P-256 ECDH, HKDF-SHA256, random 16-byte salt,
  AES-128-GCM, 4096-byte single record, `0x02` delimiter). `WebPushGateway` uses
  JDK `HttpClient` with connect/request timeouts (`DOG_PUSH_CONNECT_TIMEOUT`
  PT3S, `DOG_PUSH_REQUEST_TIMEOUT` PT5S), TTL `DOG_PUSH_TTL_SECONDS` (3600) and
  never follows redirects. `PushDeliveryService` sends batches of 20 with max 5
  attempts, exponential backoff from `DOG_PUSH_RETRY_BASE_DELAY` (PT1M, capped
  1h); 404/410/invalid subscription drops the subscription + queued payloads;
  other failures retry. Dispatcher interval defaults 5 s/5 s initial delay.
  Push payload JSON is `{topic,title,body,url,tag}` with relative in-app URL.
- **Events:** reminder scheduler defaults 60 s interval / 15 s initial delay;
  due active reminders (`dueAt <= now`, `last_notified_due_at` null or < dueAt)
  are locked and sent to owner + every household member; marker set in same
  transaction prevents duplicate scans and re-arms on recurring next dueAt.
  Moderation approve/reject and appeal uphold/overturn notify the author;
  published lost pets/community posts (approve or appeal overturn) notify active
  verified residents of the publication city excluding the author; community
  broadcast is opt-in. Text emails use `DOG_NOTIFICATIONS_FRONTEND_BASE_URL`
  (default `http://localhost:3000`) and link to `/notifications`; no private
  notes/tokens/secrets included. Moderation mutation endpoints use
  `notification-settings-user` rate limit (60/hour default).
- **Account lifecycle/API:** deletion deletes preferences, push subscriptions and
  push_outbox rows explicitly (tombstoned users are not hard-deleted); export
  includes `notificationPreferences` with defaults when no row exists and omits
  endpoints/keys.
- **Frontend:** `/notifications` from `/profile`; service worker v2 handles push
  and notification click, safe relative URLs, generic fallback; registration
  remains production-only except on-demand registration when enabling push in
  development. Localized errors: `push_unavailable`, `invalid_push_subscription`,
  `push_subscription_limit`. Playwright spec mocks browser PushManager/
  ServiceWorker/Notification and API routes.
- **Tests/live:** `NotificationsIntegrationTest` (5 tests) +
  `NotificationsPushDisabledIntegrationTest` (1) + `WebPushGatewayTest` (3 unit
  tests) + new limiter test in `RateLimitIntegrationTest`; full backend
  `./mvnw -B verify` passed **84 tests**. Playwright `tests/notifications.spec.ts`
  (2 scenarios ×2) and full suite **90 tests**;
  lint/typecheck/build 0. Live check real backend + PostgreSQL V17 + MinIO +
  Mailpit passed **214 assertions** (settings/defaults/validation, VAPID public
  key, subscription validation/transfer/owner scoping, prefs matrix, lost-pet
  broadcast/opt-out, community opt-in/reject/appeal overturn+uphold, reminder
  scheduler to owner+member with email/push envelopes and duplicate prevention,
  export without push secrets + deletion cleanup, clean logs; backend stopped,
  port 8080 free, synthetic rows/rate buckets cleaned; push dispatcher delayed
  1h so no external push delivery was attempted).
- **Open:** real browser push-service delivery is covered by the gateway unit
  test against a local HTTP server, not a live Google/Mozilla/Apple endpoint;
  production VAPID subject/contact/rotation, SMTP provider, default consent
  wording, automatic SLA escalation, city-wide fan-out batching, digests/quiet
  hours, per-device names, and retry observability/analytics remain follow-ups.

### P1-4 lost-pet improvements defaults

- **Schema:** `V18__lost_pet_improvements.sql` adds `lost_pet_reports.extended_at`
  (check requires published_at), `lost_pet_report_photos` (report_id PK/FK
  cascade, owner_id, private storage_key, image MIME, size, AV time,
  metadata_stripped, created_at) and makes `quarantined_files.dog_id` nullable
  with `lost_pet_report_id` FK + target-present check so report uploads can be
  quarantined without a dog profile.
- **Extension:** one-time +30 days (`DOG_LOST_PETS_EXTENSION_DAYS`, default 30,
  range 1..365) added to the existing `expiresAt` while `ACTIVE` and unexpired;
  sets `extendedAt`. `POST /api/v1/lost-pet-reports/{id}/extend` is author-only
  (foreign/missing 404 `lost_pet_report_not_found`), inactive/expired/closed
  `409 report_not_active`, already extended `409 report_already_extended`.
  Extension does not re-notify users; response/export include `extendedAt`.
- **Photos:** `PUT /api/v1/lost-pet-reports/{id}/photo` (multipart `file`) and
  `DELETE .../photo` are author-only while the report is `NEEDS_REVIEW` and has
  no linked dog (`409 report_photo_locked` after moderation, `409
  report_photo_not_allowed` for linked-dog reports, foreign 404). JPEG/PNG/WebP
  only, ≤10 MB, magic-byte detection, ClamAV fail-closed (`503
  file_scan_unavailable`), infected `422 file_infected` quarantined with
  `lost_pet_report_id` and no storage key/URL exposed, lossless metadata
  sanitizer (EXIF/GPS/comments stripped), random storage key; replacing deletes
  the previous object after commit, rollback cleans the new object. Signed URLs
  appear as top-level `photo` in report responses (author own list/moderator
  queue/public feed/detail only when readable), never include storage keys or
  original filenames. Moderation queue `lostPet.photo` is shown in `/moderation`;
  admin quarantine displays `dogId` or `lostPetReportId`.
- **Reports/closing/notifications:** `LOST_PET_REPORT` complaints use P0-2
  `POST /api/v1/reports` (rate-limited, one per reporter/target, author can't
  report own) and the existing feed «Пожаловаться» form; close after found uses
  `POST .../close`; newly published reports use P1-3 city-level `LOST_PETS`
  email/Web Push (author excluded, opt-out respected). No radius targeting: only
  profile city is stored, so alerts stay city-local until a safe coarse
  user-location model is decided.
- **Export/erasure:** `GET /api/v1/me/export` adds `lostPetReportPhotos` (signed
  download URLs, MIME/size/metadata/AV time, no storage keys) and
  `lostPetReports[].extendedAt`; `AccountErasureRepository` captures report-photo
  storage keys and deletes photo metadata + S3 objects/quarantine rows on account
  deletion.
- **Frontend:** `/lost-pets` shows report photo via signed URL, «Продлить на 30
  дней» on active non-extended own reports, and pending photo upload/replace/
  delete controls (`LostPetPhotoControl`); `/lost-pets/new` offers an optional
  photo for FOUND/no-profile LOST reports and creates the report first, then
  uploads the photo, showing a non-destructive error with retry guidance from
  «Мои объявления» if upload fails. Existing dog-profile reports hide the photo
  field; `/moderation` shows the photo with AV/EXIF note.
- **Tests/live:** `LostPetImprovementsIntegrationTest` (3 tests with stub scanner)
  + existing lost-pet/account/file-security/admin suites; full backend
  `./mvnw -B verify` passed **87 tests**. Playwright
  `tests/lost-pets-improvements.spec.ts` (2 scenarios ×2) and full suite
  **94 tests**; lint/typecheck/build 0. Live check real backend + PostgreSQL V18
  + MinIO + ClamAV + Mailpit passed **127 assertions** (extension once/conflicts/
  export, complaint on active lost pet, close after found; clean found-report
  photo through real ClamAV with EXIF strip + signed download, moderation queue
  photo, PNG replace deleting old object, delete/lock rules, linked-dog 409,
  export signed link, account deletion removing metadata/S3 objects; real ClamAV
  stopped → `503 file_scan_unavailable` with no photo row, restarted → clean
  upload/approval; clean logs with no PII/tokens/filenames/EXIF/storage/
  quarantine keys; backend stopped, port 8080 free, synthetic rows/buckets
  cleaned). Infected upload → quarantine by `lostPetReportId` → admin metadata
  list/purge is covered by the stub-scanner integration test; real ClamAV in this
  container did not flag EICAR embedded in JPEG bytes, so live verified the
  fail-closed outage/clean-scan behavior instead.
- **Open:** radius/frequency nearby targeting (needs product decision on storing
  coarse user location), repeatable/paid extension, post-publication photo
  editing with re-moderation, human media moderation queue, and whether email/
  push should deep-link directly to a specific report (current link is the city
  board `/lost-pets`).

### P1-5 public dog card discovery defaults

- **Schema:** `V19__public_dog_cards.sql` extends
  `content_reports_target_type_allowed` with `PUBLIC_DOG_CARD`, adds
  `owner_profiles_city_idx` for city discovery and a partial
  `dogs_public_profile_owner_idx` for opt-in cards.
- **Directory/search:** `GET /api/v1/public/dogs` requires `cityId` for guests
  (`400 city_required`) and falls back to the completed profile city for
  authenticated callers; malformed/unknown city, sex, `q` >80 chars, `limit`
  outside 1..50 (default 20) or `offset` outside 0..10000 return
  `400 invalid_filter` without echoing input. `q` is trimmed and escaped `ILIKE`
  over name/breed only; `sex` is `MALE`/`FEMALE`/`UNKNOWN`; results are ordered
  by name/id and include only `items` of the safe card shape + `total/limit/offset`.
  Cards are visible only while `publicProfile=true` and the owner is enabled,
  non-deleted and onboarded in the requested city; blocked/deleted owners and
  private cards are hidden from directory and direct card alike (same `404
  dog_not_found`). Opt-out via `PATCH /dogs/{id}/visibility` is immediate.
- **Reports:** `POST /api/v1/reports` accepts `targetType=PUBLIC_DOG_CARD` only
  for currently public cards (`404 report_target_not_found` for hidden/private/
  unknown, `400 report_own_content` for the owner, `409 report_already_exists`
  for a duplicate); admin queue returns title «Публичная карточка собаки»,
  preview `name · breed`, owner/reporter emails and never dog notes; existing
  resolve/dismiss endpoints and audit actions apply; closing a report does not
  alter the card.
- **Anti-scraping:** `RateLimitRule.PUBLIC_DOG_SEARCH` (`public-dog-search`,
  default 30/min) applies to `GET /api/v1/public/dogs` and
  `RateLimitRule.PUBLIC_DOG_CARD` (`public-dog-card`, default 60/min) to
  `GET /api/v1/public/dogs/{id}`, each in addition to `public-read`, per
  anonymous socket IP or authenticated user with HMAC-hashed bucket keys;
  `DOG_RATE_LIMIT_PUBLIC_DOG_SEARCH_LIMIT/_WINDOW` and
  `DOG_RATE_LIMIT_PUBLIC_DOG_CARD_LIMIT/_WINDOW` tune them. No nationwide
  listing, no CAPTCHA/WAF or public caching in this slice.
- **Frontend:** `/dogs` (PublicCityChooser for guests, profile city for
  authenticated users, explicit-submit name/breed search, sex filter, reset,
  summary, loading/error/empty/load-more, tiles linking to `/dogs/{id}`),
  `/dogs/{id}` report section (`ReportForm` for authorized users, «Войти, чтобы
  пожаловаться» login CTA for guests), home «Публичные карточки» entry, owner
  dog-page hint/catalog link, admin report label `PUBLIC_DOG_CARD`, localized
  `invalid_filter`/`rate_limited` errors already in `api.ts`.
- **Tests/live:** `PublicDogCardsIntegrationTest` (2 tests) +
  `RateLimitIntegrationTest.publicDogDirectoryAndCardHaveDedicatedAntiScrapingBuckets`;
  full backend `./mvnw -B verify` passed **90 tests**. Playwright
  `tests/public-dogs.spec.ts` (3 scenarios ×2) + admin queue label test in
  `tests/admin.spec.ts`; full suite **102 tests** (mobile + desktop);
  lint/typecheck/build 0. Live check real backend + PostgreSQL V19 + Mailpit +
  MinIO passed **163 assertions** (V19 constraint/indexes, city-scoped
  directory across three cities, guest/auth search and card 429s with
  Retry-After, blocked/private exclusions, immediate opt-out/opt-in, report
  create/duplicate/own/hidden/unknown, admin queue preview/resolve/conflict,
  hashed-only buckets, clean logs with no emails/tokens/notes/comment/PEPPER,
  synthetic rows cleaned; backend stopped, port 8080 free).
- **Open:** search ranking/full-text/fuzzy search, geolocation-radius search,
  CAPTCHA/edge WAF/CDN bot controls and public caching, automatic takedown or
  owner notification after a report, guest-visible blocking, and whether
  un-onboarded owners' cards should appear anywhere. Cross-section hiding across
  lost pets/reviews/dog cards is implemented in P2-2.

### P2-1 user-level blocking defaults

- **Schema:** `V20__user_blocks.sql` adds `user_blocks` (`id`, `blocker_id`,
  `blocked_id`, `target_type`, `target_id`, `created_at`; checks
  `blocker_id <> blocked_id` and `target_type IN ('COMMUNITY_POST')`; unique
  `(blocker_id, blocked_id)` plus blocker/blocked indexes). Account deletion is a
  tombstone, so `AccountErasureRepository` removes blocks where the account is
  blocker or blocked.
- **API:** `POST /api/v1/blocks {targetType:"COMMUNITY_POST", targetId}` targets
  a currently published post and resolves its author; `201 {id,targetType,
  createdAt}` without author id/email or post id. Pending/deleted/unknown post
  `404 block_target_not_found`; own post `400 block_own_content`; duplicate block
  `409 block_already_exists`; invalid enum `400 invalid_request`, missing field
  `400 validation_error`. `GET /api/v1/blocks` returns the caller's own blocks
  newest first; `DELETE /api/v1/blocks/{id}` is owner-only (`404 block_not_found`
  for foreign/missing). `RateLimitRule.BLOCK_USER` (`block-user`, default 30/h,
  `DOG_RATE_LIMIT_BLOCK_USER_LIMIT/_WINDOW`) applies to block creation only.
  No notification is sent to the blocked user.
- **Visibility/notifications:** mutual hiding in the city community feed
  (`CommunityPostRepository` filters both directions before paging/counting;
  `GET /community/posts/mine` unchanged; moderation/admin/guest/C unaffected).
  `NotificationService.notifyCommunityPostPublished` excludes recipients related
  by a block in either direction; lost-pet notifications are unchanged.
- **Export:** `GET /api/v1/me/export` adds `blockedAuthors: [{id,targetType,
  createdAt}]` for the caller's own blocks only (no blocked user id/email or
  post id).
- **Frontend:** `/community` post cards (authenticated, non-own) have
  `BlockAuthorAction` — «Заблокировать автора» → inline confirmation with
  «Заблокировать»/«Отмена», pending/error states; success shows a notice and
  reloads the feed. `/blocks` (profile link «Открыть блокировки») lists blocked
  authors with source label/date and unblock with error/success/loading/empty/
  guest states. Localized errors `block_target_not_found`, `block_own_content`,
  `block_already_exists`, `block_not_found`.
- **Tests/live:** `UserBlockIntegrationTest` (1 Testcontainers test covering
  validation/duplicate/own/pending/unknown, mutual hiding, later-approved hidden,
  filtered pagination, identity-free responses/list, foreign delete guard,
  export, unblock restore, account erasure),
  `RateLimitIntegrationTest.userBlocksAreRateLimitedPerBlocker`,
  `NotificationsIntegrationTest.communityNotificationsSkipBlockedAuthorsInBothDirections`.
  Full backend `./mvnw -B verify` passed **93 tests**. Playwright
  `tests/blocks.spec.ts` (2 scenarios ×2) and full suite **106 tests**;
  lint/typecheck/build 0. Live check real backend + PostgreSQL V20 + Mailpit +
  MinIO passed **154 assertions** (V20 checks/indexes, auth/validation,
  mutual feed hiding and filtered paging, later-approved hidden, notification
  exclusion both ways, 429 `block-user` + Retry-After, identity-free list,
  foreign unblock guard, export safety, unblock restore + notification resumed,
  block removal on account deletion, hashed-only buckets, clean logs with no
  emails/tokens/post markers/PEPPER, synthetic rows cleaned; backend stopped,
  port 8080 free).
- **Open:** admin/support visibility or audit of user blocks; block reasons and
  reporting integration; author display names for a clearer block list; and
  guest-visible content remains unaffected. Cross-section visibility across lost
  pets, place reviews and public dog cards is implemented in P2-2 below.

### P2-2 cross-section blocking defaults

- **Schema:** `V21__cross_section_blocking.sql` extends
  `user_blocks_target_type_allowed` to `COMMUNITY_POST`, `LOST_PET_REPORT`,
  `PLACE_REVIEW`, `PUBLIC_DOG_CARD`. One block per `(blocker_id, blocked_id)`
  remains global across all supported surfaces.
- **Targets:** `UserBlockService` resolves authors via `BlockTargetInfo` ports:
  `CommunityPostService` (currently `PUBLISHED`), `LostPetReportService`
  (`isPubliclyReadable()` — active, closed or expired; pending/rejected hidden),
  `ReviewService` (`PUBLISHED` only), `DogService` (`findPublicCardById` — public
  opt-in card with active/non-deleted owner). Pending/private/hidden/unknown
  `404 block_target_not_found`; own content across all types `400
  block_own_content`; duplicate `409 block_already_exists`; unknown enum
  `400 invalid_request`; missing fields `400 validation_error`.
- **Visibility:** authenticated viewers with mutual block relationships:
  - lost-pet feed queries (`findVisibleFeed`/`findVisibleFeedByType` + counts)
    exclude hidden authors before paging/total; direct `GET
    /lost-pet-reports/{id}` returns `404 lost_pet_report_not_found` for hidden
    authors;
  - place review list (`findVisiblePublished`, `countVisiblePublished`,
    `averageVisibleRating`) hides blocked authors and recomputes `total` and
    `averageRating` over visible published reviews;
  - public dog directory native SQL excludes `user_blocks` relationships in
    both directions for an optional authenticated `viewerId` (counts and paging
    filtered); direct `GET /api/v1/public/dogs/{id}` returns `404 dog_not_found`
    for hidden owners;
  - community feed (P2-1) and P1-3 community/lost-pet published notifications
    skip recipients with a block relationship to the author in either direction
    (`cityResidents` exclusion using `BlockVisibilityService`).
  Guests, unrelated users, own lists (`/mine`, `/reviews/me`) and
  moderation/admin queues are unaffected; unblock restores visibility
  immediately; erasure removes blocks both ways.
- **Frontend:** `BlockAuthorAction` takes `targetType` (plus confirm/success
  copy) and is used on `/community` (`COMMUNITY_POST`), `/lost-pets`
  (`LOST_PET_REPORT`), review cards on `/places/{id}` (`PLACE_REVIEW`, reloads
  reviews with new totals/averages) and `/dogs/{id}` (`PUBLIC_DOG_CARD`, shows a
  «Карточка скрыта» state with catalog link after success). `/blocks` lists
  labels «Автор публикации в сообществе», «Автор объявления о потеряшке»,
  «Автор отзыва о месте», «Владелец публичной карточки собаки» and updated
  cross-section hints; own content and guests see no block button.
- **Tests/live:** `UserBlockIntegrationTest` adds the cross-section Testcontainers
  test (2 tests total), `NotificationsIntegrationTest` adds
  `lostPetNotificationsSkipBlockedAuthorsInBothDirections` (7 tests).
  Full backend `./mvnw -B verify` passed **95 tests**. Playwright
  `tests/cross-blocking.spec.ts` (4 scenarios ×2) and full suite **114 tests**;
  lint/typecheck/build 0. Live check real backend + PostgreSQL V21 + Mailpit +
  MinIO passed **192 assertions** (V21 target constraint, validation per target,
  block via dog card/lost pet/review, mutual hiding in lost-pet feeds/details,
  reviews totals/averages, dog directory/direct links, lost-pet notification
  exclusion both ways, export/foreign unblock guards, unblock restore +
  notification resumed, hashed-only buckets, clean logs with no emails/tokens/
  markers/PEPPER, synthetic rows cleaned; backend stopped, port 8080 free).
- **Open:** admin/moderation visibility and block journal/reasons; guest-visible
  blocking (no viewer identity); per-content-type scoping vs global per-author
  block; author display names for block lists; at the time of P2-1/P2-2,
  comments/reactions/photos and place photos/comments remained P2 (community
  comments, reactions and place comments were added later in P2-4/P2-5/P2-6).

### P2-3 trusted publishers defaults

- **Schema:** `V22__trusted_publishers.sql` adds `app_users.phone_e164`,
  `phone_verified_at`, `trusted_publisher`, `trusted_source`
  (`MANUAL`/`PHONE_EMAIL`), `trusted_at`, `trusted_by` with format/state checks
  and unique partial verified-phone index; `phone_verification_codes` (HMAC
  code hash, TTL, attempts 0..5, used_at, cascade delete); `auto_published`
  columns plus relaxed moderation-state checks on `community_posts`,
  `lost_pet_reports`, `place_reviews`, `place_suggestions`; audit actions
  `USER_TRUST_GRANTED`/`USER_TRUST_REVOKED`.
- **Phone verification (P2-3 test mode; since P2-7 superseded for users by the
  Telegram bot and disabled by default):** `POST /api/v1/me/phone/request {phone}`
  normalizes Russian `8`/`7`/10-digit local and E.164 input to `+7...`/`+...`,
  validates `^\+[1-9][0-9]{9,14}$`, rejects phones verified by another account
  (`409 phone_already_used`), enforces `phone-code-user` and `phone-code-phone`
  (5/h each) and stores only an HMAC-SHA256 hash keyed with
  `DOG_PHONE_CODE_PEPPER` (TTL `DOG_PHONE_CODE_TTL`, default `PT10M`).
  The 6-digit code is queued to the account email via `email_outbox`
  (Mailpit locally) as test delivery; no code is logged or stored plaintext.
  `POST /api/v1/me/phone/verify {phone,code}` fails with
  `400 phone_code_invalid` on wrong/expired/used code and persists failed
  attempts even though the request is transactional; success stores the
  verified phone and auto-grants trust (`PHONE_EMAIL`) when email is verified.
- **Admin/trust lifecycle:** `PATCH /api/v1/admin/users/{id}/trust {trusted}` is
  ADMIN-only: manual grant works without phone (`source=MANUAL`,
  `trustedBy=admin`), repeat is `409 admin_conflict`; revoke works even when
  email+phone stay verified and clears trust fields only. Audit rows store
  `source=MANUAL` / `previous=<source>`. Automatic grant occurs only during
  verification; an admin-revoked account is not auto-regranted without a new
  grant/verification. `/api/v1/admin/users` adds `phoneVerified`,
  `trustedPublisher`, `trustedSource`, `trustedAt`; `/api/v1/me` adds own
  `phone`, `phoneVerified`, `trustedPublisher`, `trustedSource`.
- **Auto-publication:** trusted community posts `PUBLISHED` + community
  notification; trusted lost pets `ACTIVE` with expiry + lost-pet notification
  (trusted active auto-published reports may manage report photos while
  ACTIVE); trusted reviews `PUBLISHED` (visible in list/average); trusted place
  suggestions `APPROVED` with place `verificationStatus=USER_SUBMITTED`,
  `lastVerifiedAt=NULL` (never `MODERATOR_VERIFIED` without moderator; admin
  publications publishedAt falls back to created_at). Auto-published rows have
  `moderated_by/at=NULL`, `auto_published=true`, no moderation-approved
  notification, and are excluded from the moderation queue; rate limits,
  validation, blocks and reports still apply. Untrusted content stays
  `NEEDS_REVIEW`/`PENDING` with existing moderation/appeals.
- **Export/erasure:** export `account` includes own phone/trust fields; erasure
  deletes `phone_verification_codes`; tombstone clears phone/trust fields.
- **Frontend:** `/profile` «Телефон и доверенный автор» card (trusted badge and
  source; at P2-3 a request/verify/resend email test-mode flow with localized
  errors; since P2-7 replaced by the Telegram-bot deep-link/polling flow and
  email test mode disabled by default); trusted-aware intros/buttons/success states on
  `/community/new`, `/lost-pets/new`, `/places/suggest` (place link) and
  `/places/{id}` reviews; trusted active lost-pet photo management; `/admin`
  users tab phone/trust facts and grant/revoke; audit action labels.
- **Tests/live:** `TrustedPublisherIntegrationTest` (2 tests),
  `RateLimitIntegrationTest.phoneCodeRequestsAreRateLimitedPerUserAndPhone` (12
  tests in class), full backend `./mvnw -B verify` passed **98 tests**;
  Playwright `tests/trusted-publishers.spec.ts` (3 scenarios ×2) and full suite
  **120 tests**; lint/typecheck/build 0. Live check real backend + PostgreSQL V22
  + Mailpit + MinIO passed **130 assertions** (V22 schema/checks/indexes, phone
  normalization/code hash/attempts/auto-trust, duplicate phone, admin manual
  grant/revoke with verified phone + audit, export/erasure, trusted publication
  across posts/lost pets/places/reviews with notifications and queue exclusion,
  USER_SUBMITTED not MODERATOR_VERIFIED, revoked/regular users pre-moderated,
  hashed-only buckets, clean logs without emails/tokens/phone/code/markers/
  peppers, synthetic rows cleaned; backend stopped, port 8080 free).
- **Open:** SMS fallback provider/credentials/sender/cost policy for users
  without Telegram and production Telegram bot token/public HTTPS webhook
  operations (P2-7 replaces email test delivery with the free Telegram bot;
  legacy email test mode is disabled by default); change-verified-phone UI;
  place comments moderation integration; per-type trust scope; manual-grant
  criteria/transparency; rejected/auto-published abuse process; no
  auto-published moderation-audit action beyond the `auto_published` column.

### P2-4 community comments defaults

- **Schema:** `V23__community_comments.sql` creates `community_comments` with a
  post FK (`ON DELETE CASCADE`), author FK, `body` 1..1000 trimmed chars,
  `status` `NEEDS_REVIEW`/`PUBLISHED`/`REJECTED`, `published_at`,
  `moderated_by/at`, `rejection_reason`/`rejection_comment`,
  `auto_published` and moderation/auto-publish state checks, plus
  `community_comments_post_idx`, `community_comments_queue_idx` and
  `community_comments_author_idx`. It extends target-type checks with
  `COMMUNITY_COMMENT` for moderation actions/appeals, content reports and user
  blocks and adds comment audit action codes.
- **API/moderation:** `POST /api/v1/community/posts/{postId}/comments {body}` is
  authenticated, rate-limited by `community-comment-user` (30/h default) and
  requires a completed profile city; the post must be `PUBLISHED` (missing,
  pending or rejected → `404 post_not_found`). Regular comments start
  `NEEDS_REVIEW`; trusted publishers' comments are `PUBLISHED` immediately with
  `auto_published=true`, `moderated_by/at=NULL` and no queue item. `GET
  /api/v1/community/posts/{postId}/comments` is public, returns published
  comments oldest first (`created_at ASC, id ASC`; `limit` 20 default, 1..50;
  `offset` 0..10000; `400 invalid_filter`), excludes block-hidden authors
  mutually before total/paging for authenticated viewers and returns `404
  post_not_found` for unpublished/missing/hidden posts. `GET
  /api/v1/community/comments/mine` returns own comments in any status;
  `DELETE /api/v1/community/comments/{id}` is author-only (`204`, else `404
  comment_not_found`, hard delete). Queue filter/decisions:
  `type=COMMUNITY_COMMENT`, item view `communityComment {commentId, postId,
  postPreview, body}` (preview ~160 chars), `POST
  /api/v1/moderation/community-comments/{id}/approve|reject`; audit actions
  `COMMUNITY_COMMENT_PUBLISHED`/`COMMUNITY_COMMENT_REJECTED`; repeat decisions
  `409 moderation_conflict`. Rejections use the shared reason vocabulary,
  rejection comment, 14-day single appeal (`targetType=COMMUNITY_COMMENT`,
  actions `COMMUNITY_COMMENT_APPEAL_UPHELD`/`_OVERTURNED`) and admin
  uphold/overturn. Admin overview/publications/reports/appeals include comments
  and label them «Комментарий сообщества» / «комментарий к публикации».
- **Notifications/blocks/reports/export:** a published comment notifies only
  the post author (opt-in `COMMUNITY` topic), skipping self-comments and
  blocked pairs in either direction and never exposing commenter identity.
  `COMMUNITY_COMMENT` is accepted by reports and blocks for published comments
  on published posts (pending/rejected hidden); block hiding applies to comment
  lists; admin report preview/title/author email show the comment; export adds
  `communityComments` (with `autoPublished`) and comment blocks remain in
  `blockedAuthors`; erasure deletes own comments/blocks and deleting a post
  cascades its comments.
- **Frontend/tests/live:** `/community` comments panel + «Мои комментарии»,
  `/moderation` comment cards/filter, `/admin` comment publications filter and
  labels; Playwright `tests/comments.spec.ts` (3 scenarios ×2) → full suite
  **126 tests**; `CommunityCommentsIntegrationTest` (2 tests) +
  `RateLimitIntegrationTest.communityCommentsAreRateLimitedPerUser` → backend
  **101 tests**; live check on real backend + PostgreSQL V23 + Mailpit/MinIO
  passed **165 assertions** (schema/guards/trusted+regular flows/queue/decisions/
  appeal/audit/notifications/blocks/reports/delete/export/erasure/hashed-only
  buckets/clean logs/cleanup; backend stopped, port 8080 free).
- **Open:** replies/threading, editing, comment counts in the feed, direct
  post/comment permalinks, guest commenting, comments outside community posts
  (place reviews/places), notifications beyond the post author, automatic
  takedown after resolved reports, rate-limit tuning for busy threads. Reactions,
  comment photos (up to 2) and public author summaries/avatars were added later
  in P2-5/P2-10/P2-9.

### P2-5 community reactions defaults

- **Schema:** `V24__community_reactions.sql` creates `community_reactions` with
  `id`, `user_id` (FK `app_users`, `ON DELETE CASCADE`), polymorphic
  `target_type` (`COMMUNITY_POST`/`COMMUNITY_COMMENT`), `target_id`,
  `reaction` (`SUPPORT`/`PAW`), `created_at`, `updated_at`, CHECK constraints
  for target/reaction values, unique `(user_id, target_type, target_id)` and
  indexes on `(target_type, target_id)` and `(user_id, created_at DESC, id DESC)`.
- **API:** `PUT /api/v1/community/posts/{postId}/reaction {reaction}` and
  `DELETE .../reaction`; `PUT|DELETE
  /api/v1/community/comments/{commentId}/reaction`. Authenticated only; guests
  get `401 unauthenticated`. Unknown enum → `400 invalid_request`; missing/null
  reaction → `400 validation_error`; pending/rejected/missing/block-hidden
  target → `404 post_not_found` or `404 comment_not_found`. Rate limit
  `community-reaction-user` (default 120/h per user) counts set, switch and
  remove. Set/switch is an atomic native upsert (repeat of the same reaction is
  a no-op; changed reaction updates one row), remove is an idempotent scoped
  delete. Responses return the updated `{targetId, targetType,
  counts:{SUPPORT,PAW}, total, myReaction}` summary; post/comment list/create
  responses embed `reactions` and `myReaction` is `null` for guests. No
  pre-moderation, audit entries or notifications are created for reactions.
- **Visibility/blocks:** authenticated viewers get counts with authors hidden
  by mutual blocks excluded in both directions, and cannot react to content
  hidden from them (post author or comment author hidden); removing one's own
  reaction still works after a block and returns block-filtered counts; guest
  counts include all reactions. Summaries never include user ids or emails.
- **Export/erasure/cleanup:** export adds `communityReactions` (own rows);
  deleting a comment removes its reactions, deleting a post removes reactions on
  the post and its comments; erasure deletes the user's reactions plus
  reactions targeting the user's posts/comments (including comments on the
  user's posts).
- **Frontend/tests/live:** `ReactionBar` on feed post cards and published
  comment items — authenticated pills with counts/`aria-pressed`/disabled
  pending/inline errors, guest read-only chips with count-aware labels; no
  reaction controls in own lists. Playwright `tests/reactions.spec.ts`
  (2 scenarios ×2) → full suite **130 tests**; `CommunityReactionsIntegrationTest`
  (2 tests) + `RateLimitIntegrationTest.communityReactionsAreRateLimitedPerUser`
  → backend **104 tests**; live check on real backend + PostgreSQL V24 +
  Mailpit/MinIO passed **223 assertions** (schema/guards/set-switch-remove/feed
  summaries/comment reactions/export/blocks/erasure/deletes/hashed-only
  buckets/clean logs/cleanup; backend stopped, port 8080 free).
- **Open:** final reaction set/emoji/design and whether more types are needed;
  reactions on other content types (lost pets, place reviews, places, dog
  cards); reaction notifications/digests; ranking/popularity sorting;
  spam/brigading detection and rate-limit tuning for viral posts; realtime
  counts; reaction controls in own lists/admin visibility.

### P2-6 place comment defaults

- **Schema:** `V25__place_comments.sql` creates `place_comments` with `place_id`
  FK `places` (`ON DELETE CASCADE`), `author_id` FK `app_users`, body 1..1000
  trimmed chars, `moderation_status` `NEEDS_REVIEW`/`PUBLISHED`/`REJECTED`,
  `published_at`, `moderated_by/at`, rejection reason/comment,
  `auto_published`, state checks and place/queue/author indexes; extends
  `PLACE_COMMENT` target/action checks for moderation actions, appeals, content
  reports and user blocks (`PLACE_COMMENT_PUBLISHED`/`REJECTED`/`APPEAL_UPHELD`/
  `_OVERTURNED`).
- **API/moderation:** `GET /api/v1/places/{placeId}/comments?limit=&offset=`
  (public, default limit 20, max 50, offset 0..10000, `400 invalid_filter`;
  published comments newest first; missing/hidden place `404 place_not_found`;
  block-hidden authors excluded mutually for authenticated viewers);
  `GET /api/v1/places/{placeId}/comments/mine` (authenticated, own comments in
  any status); `POST /api/v1/places/{placeId}/comments {body}` (authenticated,
  `place-comment-user` 20/h, publicly visible non-demo place required: hidden/
  missing `404 place_not_found`, demo `400 comment_not_allowed`, validation
  `400 validation_error`; regular `NEEDS_REVIEW`, trusted `PUBLISHED` with
  `auto_published=true`, `moderated_by/at=NULL` and no queue entry);
  `DELETE /api/v1/places/comments/{commentId}` (author-only, `204`, foreign/
  missing `404 comment_not_found`). Authors are never exposed. Queue
  `type=PLACE_COMMENT` with `placeComment {commentId, placeId, placeName, body}`;
  `POST /api/v1/moderation/place-comments/{id}/approve|reject` with shared
  rejection vocabulary, audit actions and moderation-topic author
  notifications; rejected comments use the 14-day single appeal flow
  (`targetType=PLACE_COMMENT`, admin uphold/overturn); admin overview/
  publications/reports/appeals include comments; comments never change the
  place rating/reviews.
- **Blocks/reports/export/erasure:** `PLACE_COMMENT` report/block targets are
  valid only for published comments on publicly visible places (demo rule at
  block/report time follows place visibility); blocks hide comment authors in
  place comment lists; export adds `placeComments` (place name, body, status,
  timestamps, rejection fields, `autoPublished`); erasure deletes own place
  comments and places removed without reviews cascade their comments.
- **Frontend/tests/live:** `PlaceComments` on non-demo `/places/{id}` with
  lazy list (loading/empty/error/retry, «Показать ещё комментарии», report/
  block actions), moderation-aware form (trusted hint/notice or pending
  notice, disabled/error states, guest login hint) and «Мои комментарии к
  месту» (statuses/appeals/delete); `/moderation` «Комментарии к местам»
  filter/cards; `/admin` filter and labels; `/blocks` label. Playwright
  `tests/place-comments.spec.ts` (4 scenarios ×2) → full suite **138 tests**
  (updated `places.spec.ts`/`moderation.spec.ts` locators to scope the existing
  reviews section); `PlaceCommentsIntegrationTest` (2 tests) +
  `RateLimitIntegrationTest.placeCommentsAreRateLimitedPerUser` → backend
  **107 tests**; live check on real backend + PostgreSQL V25 + Mailpit/MinIO
  passed **169 assertions** (V25 schema/guards/trusted+regular flows/queue/
  decisions/appeal/audit/notifications/blocks/reports/delete/export/erasure/
  place cascade/hashed-only buckets/clean logs/cleanup; backend stopped, port
  8080 free).
- **Open:** place comment replies/editing/photos; reactions on place comments;
  notifications to place author/suggestor or subscribers (none now);
  comment counts on place cards/search; direct comment permalinks; rate-limit
  tuning; revisiting the demo-place no-comments rule if demo content changes;
  human media moderation for place photos (still not implemented).

### P2-7 Telegram-bot phone verification defaults

- **Schema:** `V26__telegram_phone_links.sql` adds `telegram_phone_links`
  (`id`, `user_id` FK `app_users` cascade, unique `token_hash` SHA-256 hex,
  `status` `PENDING`/`CONSUMED`/`FAILED`/`CANCELLED`, `telegram_user_id`,
  `chat_id`, `failure_code` `phone_already_used`/`invalid_phone`/
  `invalid_contact`, `expires_at`, `created_at`, `consumed_at`, state/expiry
  checks, user/telegram partial indexes). No plaintext token, phone number or
  Telegram name/username is stored in this table.
- **Config/bot setup:** `DOG_TELEGRAM_BOT_TOKEN`, `DOG_TELEGRAM_BOT_USERNAME`,
  `DOG_TELEGRAM_WEBHOOK_SECRET`, `DOG_TELEGRAM_API_BASE_URL` (default
  `https://api.telegram.org`), `DOG_TELEGRAM_LINK_TTL` (default `PT10M`),
  `DOG_TELEGRAM_SEND_TIMEOUT` (default `PT5S`). Telegram is enabled only when
  token, bot username and webhook secret are all configured; otherwise start
  and webhook return `503 telegram_unavailable`. Production: create a bot via
  BotFather, set `DOG_TELEGRAM_BOT_USERNAME`/`DOG_TELEGRAM_BOT_TOKEN`, expose a
  public HTTPS webhook and call Bot API `setWebhook` with
  `url=https://<host>/api/v1/telegram/webhook` and
  `secret_token=<DOG_TELEGRAM_WEBHOOK_SECRET>`. The bot token is used only in
  the Bot API URL and never logged.
- **Flow:** `POST /api/v1/me/phone/telegram/start` (authenticated,
  `phone-code-user` 5/h) cancels prior pending links, stores only the SHA-256
  hash of a 32-byte base64url token (TTL 10 min) and returns
  `{status:"link_ready",botUsername,deepLink:"https://t.me/<bot>?start=<token>",expiresAt}`.
  `GET /api/v1/me/phone/telegram/status` returns
  `NONE`/`PENDING`/`EXPIRED`/`FAILED` (`errorCode`)/`VERIFIED` plus own
  phone/trust fields. `POST /api/v1/telegram/webhook` requires
  `X-Telegram-Bot-Api-Secret-Token` (constant-time compare; wrong/missing
  `403 forbidden`, malformed JSON `400 invalid_request`, disabled
  `503 telegram_unavailable`): `/start <token>` binds the Telegram user/chat to
  a pending unexpired link not owned by another Telegram user and replies with
  a `request_contact` keyboard («Поделиться номером»); `/start` without payload
  and unknown/expired tokens get help/invalid replies; `contact` updates must
  have `contact.user_id == from.id` and an active pending link, normalize the
  phone with the shared normalizer, enforce `phone-code-phone` 5/h, reject a
  phone verified by another account (`FAILED phone_already_used`), and on
  success store the verified E.164 phone, consume the link, auto-grant trust
  when email is verified and reply with `remove_keyboard`. Telegram API reply
  failures are best-effort; bot-authored messages/unsupported updates are
  ignored with `200`.
- **Legacy email mode:** `/api/v1/me/phone/request|verify` return
  `503 phone_test_mode_disabled` unless
  `DOG_PHONE_TEST_EMAIL_ENABLED=true` (local diagnostics/tests only; profile UI
  no longer uses it). Existing P2-3 integration tests and the test-mode rate
  limit test explicitly enable it.
- **Frontend/tests/live:** `/profile` «Телефон и доверенный автор» starts the
  Telegram flow, shows «Открыть Telegram-бота» (`target=_blank`), «Отменить»
  and expiry hint, polls status every 1.5 s, refreshes the profile and shows
  the trusted-author success notice on `VERIFIED`, or localized inline errors
  on start failure/`FAILED`/`EXPIRED`. Playwright
  `tests/trusted-publishers.spec.ts` updated (start retry → link → polling →
  auto-trust); full suite **138 tests**. `TelegramPhoneIntegrationTest` +
  `RateLimitIntegrationTest.telegramPhoneStartsAreRateLimitedPerUser` → backend
  **109 tests**; live check with real backend + PostgreSQL V26 + Mailpit/MinIO
  + local Bot API stub passed **142 assertions** (V26 schema/email-mode
  disabled/secret & malformed webhook guards/bind/hijack/help/invalid/foreign
  contact/own contact/real HTTP sendMessage keyboard/duplicate phone/expiry/
  Telegram 500 resilience/start rate limit/erasure/hashed-only buckets/clean
  logs/cleanup; backend stopped, port 8080 free).
- **Open:** SMS fallback for users without Telegram and SMS login later;
  Telegram availability/blocking and legal/privacy review (Telegram as data
  processor, consent/copy); production bot token management, public HTTPS
  webhook hosting and Bot API monitoring; change-verified-phone UI beyond a new
  verification; periodic purge/retention for link history; admin visibility
  into Telegram links (none now); bot command surface beyond `/start` and
  contact sharing; abuse monitoring/rate-limit tuning; a Telegram account that
  changes its Telegram phone later could verify a new Doghood account with the
  new number while the old verified phone stays on the first account (unique
  phone per account still prevents duplicates) — product policy open.

### P2-8 community post photo defaults

- **Schema:** `V27__community_post_photos.sql` adds `community_post_photos`
  (`id`, `post_id` FK `community_posts` cascade, `owner_id` FK `app_users`
  cascade, unique random `storage_key`, `mime_type` JPEG/PNG/WebP only,
  `size_bytes > 0`, `antivirus_checked_at`, `metadata_stripped`, `created_at`,
  ordered post index + owner index) and adds nullable
  `quarantined_files.community_post_id` (FK cascade) with a three-way
  target-present check (`dog_id` or `lost_pet_report_id` or
  `community_post_id`) and index. No original filenames, client MIME types,
  EXIF/GPS values or image bytes are stored in the database.
- **API:** `POST /api/v1/community/posts/{postId}/photos` (authenticated
  `multipart file`, `upload-user` 30/h per user before validation/scan) accepts
  JPEG/PNG/WebP ≤10 MB by magic bytes, runs the fail-closed antivirus
  (`503 file_scan_unavailable` on outage, `422 file_infected` + private
  quarantine on infection `quarantine/<uuid>.<ext>`), strips EXIF/GPS/XMP/
  comments/unknown chunks/trailing bytes losslessly, stores only sanitized
  bytes under a random private key and returns `201
  {id,mimeType,sizeBytes,createdAt,downloadUrl,downloadUrlExpiresAt}` (5-minute
  signed URL default). Allowed only while the post is `NEEDS_REVIEW`, or on a
  `PUBLISHED` `autoPublished` post while the author is still trusted; otherwise
  `409 post_photo_not_allowed`. Missing/foreign post `404 post_not_found`, max
  4 photos per post enforced under the post row lock (`409
  post_photo_limit_reached` on the fifth). `DELETE
  /api/v1/community/posts/{postId}/photos/{photoId}` is author-only in any post
  status (`204`; deletes the private object after commit; missing/already
  deleted `404 photo_not_found`, foreign/missing post `404 post_not_found`).
- **Moderation/visibility:** photos share the post's moderation decision; the
  `COMMUNITY_POST` moderation queue view includes `photos` preview URLs, own
  list includes photos in any status, and the public city feed includes photos
  only for published posts. Public/feed/own/queue DTOs expose signed URLs and
  metadata only (no storage keys, original filenames, author emails/ids or
  photo owner ids). Blocks/notifications/reactions/comments continue to target
  the post as a whole. Infected uploads are rejected before any photo row and
  quarantined with `community_post_id` (no dog/report target); admin quarantine
  metadata lists `communityPostId` without key/URL/filename and purge deletes
  the object (`QUARANTINE_PURGED`).
- **Cleanup/export/erasure:** the private S3 bucket stays private (signed
  URLs only); deleting a post publishes `CommunityPostDeletingEvent`, after which photo and
  quarantined objects are deleted on commit and rows cascade in PostgreSQL.
  Account erasure collects `community_post_photos` keys together with other
  private objects, deletes photo/post/quarantine rows and removes storage
  objects after commit. `GET /api/v1/me/export` adds `communityPostPhotos`
  (`postId`, MIME/size, `metadataStripped`, AV timestamp and temporary signed
  link) without storage keys or filenames.
- **Frontend/tests/live:** `/community/new` adds an optional multi-file picker
  (client checks ≤4 files and ≤10 MB each), uploads sequentially after post
  creation, shows progress, keeps partial success with failed filenames and
  «Повторить загрузку фото», and shows the AV/EXIF hint. `PostPhotoGrid` renders
  signed photos in the feed, «Мои публикации» and the moderation queue;
  own-photo deletion buttons update both own list and matching feed card with
  inline error retry. Playwright `tests/community.spec.ts` adds two scenarios
  (picker/limit/partial-failure retry; feed/mine display + delete error
  recovery) and `tests/moderation.spec.ts` checks the moderation photo preview;
  full suite **142 tests**. `CommunityPostPhotosIntegrationTest` (2 tests with
  PostgreSQL V27 + MinIO + stub AV: validation/AV/sanitize/order/queue/approve/
  append lock/delete/limit/invalid-file errors/trusted/export/erasure/quarantine + post-delete
  cleanup) and `RateLimitIntegrationTest.communityPostPhotosReuseUploadLimitBeforeFileValidation`
  → backend **112 tests**. Live check on real backend + PostgreSQL V27 +
  Mailpit/MinIO + real ClamAV passed **241 assertions** (V27
  schema/constraints/indexes, invalid uploads, real sanitized JPEG/PNG fetch +
  private objects, queue/feed/own visibility, append lock, own delete + object
  removal, per-post limit, rejected post, post-delete cleanup, trusted
  grant/revoke flow, real ClamAV clean scans + real ClamAV outage failing
  closed without rows, local zINSTREAM proxy injecting `Eicar-Test-Signature
  FOUND` for quarantine/admin list/purge/post-delete cleanup, `upload-user`
  429 hashed buckets, export links, erasure cleanup, clean logs; synthetic rows
  and bucket cleaned, backend stopped, port 8080 free).
- **Open:** additional human media moderation/image classification beyond post
  moderation + AV; thumbnails/compression/re-encoding (sanitized originals up
  to 10 MB are served); adding photos from «Мои публикации» to a pending post
  after leaving the success panel (now only at creation with retry there; a
  pending post can be deleted and re-posted); replies, editing, alt text/order
  controls, per-photo reports/takedown (reports/blocks currently target the
  whole post); rejected-post photo retention until post deletion/appeal;
  CDN/caching for signed media URLs. Comment photos were added separately in
  P2-10.

### P2-9 author profiles, follows and personal feed defaults

- **Schema:** `V28__author_profiles_and_follows.sql` adds `owner_profiles.username`
  (NOT NULL, unique, lowercase check, 3–30 `[a-z0-9._]`, starts/ends
  alphanumeric; existing rows backfilled as `user_<12 hex>`),
  `display_name` (nullable 1–80), `bio` (nullable 1–300) and
  `profile_updated_at`; `profile_avatars` (`user_id` PK/FK cascade, unique
  random `storage_key`, MIME JPEG/PNG/WebP, size >0, AV/EXIF flags,
  `created_at`); `author_follows` (`id`, `follower_id`/`followee_id` FK
  cascade, unique `(follower_id, followee_id)`, no-self check, followee index);
  and `quarantined_files.avatar_user_id` (FK cascade) included in the
  target-present check/index.
- **Profile API/privacy:** `GET /api/v1/profiles/{username}` (public, with
  optional viewer token) returns `username`, nullable `displayName`/`bio`,
  `trustedPublisher`, signed `avatar`, `postsCount` (published only),
  `followersCount`, `followingCount`, `following` and `self`. Account UUID,
  email, phone, city, role and trust source are never returned. Usernames are
  normalized lowercase and editable; `displayName`/`bio` are trimmed plain text
  (control chars rejected; bio allows newline/tab; blank becomes null). New
  accounts receive a neutral generated `user_<12 hex>` username so registration
  is never blocked; invalid/taken handles return `400 validation_error` /
  `409 username_taken`. `PATCH /api/v1/me/profile` (`profile-update-user` 20/h)
  updates own fields and returns the extended `OwnerProfileResponse`
  (`/api/v1/me` also includes username/displayName/bio/avatar).
- **Avatars:** `PUT /api/v1/me/profile/avatar` (`upload-user` limit) accepts
  JPEG/PNG/WebP ≤10 MB by magic bytes, fails closed on AV outage, strips
  EXIF/GPS/comments/trailing data losslessly and stores only sanitized bytes
  under a random private key; infected uploads return `422 file_infected` and
  are quarantined with `avatar_user_id` (no dog/report/post target); replacement
  and `DELETE` remove old private objects after commit. Responses expose only a
  short-lived signed URL. Admin quarantine metadata adds `avatarUserId` without
  key/path/filename.
- **Follows/blocks:** `POST/DELETE /api/v1/profiles/{username}/follow`
  (`follow-user` 60/h per authenticated user) are idempotent, return
  `{following,followersCount,followingCount}`, reject self with `400
  follow_self` and hide missing/deleted/disabled/blocked profiles behind `404
  profile_not_found`. Public profiles/posts are mutually hidden for blocked
  pairs; `UserBlockService` publishes `UserBlockedEvent` and follow rows between
  the pair are deleted in both directions (unblock does not restore follows).
  Guest profile reads stay available for a blocked account; follow UI for guests
  is a login link. Blocking/posts visibility still follow the shared block rules.
- **Public posts grid:** `GET /api/v1/profiles/{username}/posts?limit=&offset=`
  returns newest-first `PUBLISHED` community posts of that author only (pending,
  rejected, hidden/deleted accounts never appear), with the same author
  summary/photos/signed reactions and `404 profile_not_found` for hidden
  profiles. Public profile `postsCount` uses the same published-only count.
  `GET /api/v1/me/export` adds `account.username/displayName/bio/avatar`
  (signed link) and `authorFollowing` usernames/display names; erasure deletes
  `profile_avatars`, `author_follows` both directions, posts/comments and
  quarantine rows/objects.
- **Personal feed / future ads:** `GET /api/v1/community/posts?feed=for-you`
  requires authentication and a completed profile city; it returns followed
  authors' published posts across all cities first (`feedSource:"FOLLOWING"`,
  newest first) and then published posts from the viewer's city by authors not
  followed yet (`feedSource:"CITY_RECOMMENDED"`), excluding the viewer and all
  blocked authors; pagination offset/limit spans the combined sequence and
  `total` = both counts. The legacy city feed (guest/`cityId` or no `feed`)
  keeps its existing behavior (`feedSource:"CITY"` on items). `feedSource`
  `PROMOTED` and the section-based composer are reserved for future advertising;
  no promoted items, ad accounts or fake ads exist in this slice. Invalid `feed`
  → `400 invalid_filter`; anonymous `feed=for-you` → `401 unauthenticated`.
  Community post/comment DTOs add public `author {username, displayName,
  avatarUrl, avatarUrlExpiresAt, trustedPublisher}`; moderation/admin queues
  remain anonymous.
- **Frontend/tests/live:** `/u/[username]` is an Instagram-like public profile
  (large avatar/initials, display name, `@username`, trusted badge, bio,
  posts/followers/following counters, follow/unfollow button with pending/error/
  success states, published posts grid, guest login CTA); `/profile` has a
  «Публичный профиль» editor (avatar upload/remove via file picker, @username,
  display name, bio, inline validation/server errors, link to own profile).
  Community feed cards and comments link authors via `AuthorLink`/avatar,
  personal feed shows «Подписки»/«Рекомендации города» source badges; legacy
  mocks without `author` keep the neutral fallback label. Playwright
  `tests/author-profiles.spec.ts` adds 3 scenarios (profile editor +
  validation/conflict/avatar retry/remove + own profile; feed source badges →
  profile → follow error retry/unfollow; guest profile + login CTA) — full
  suite **148 tests**. `AuthorProfilesIntegrationTest` (1
  comprehensive Testcontainers test with AV stub + MinIO: defaults/validation,
  uniqueness, public privacy, avatar strip/replace/quarantine/admin purge,
  follows/idempotency/auth/self, profile posts, composed feed ordering/paging/
  exclusions, block follow cleanup/visibility/unblock, export, avatar delete,
  account erasure) + `RateLimitIntegrationTest.profileUpdatesAndFollowsAreRateLimitedPerUser`
  → backend **114 tests**. Live check on real backend +
  PostgreSQL V28 + Mailpit/MinIO + real ClamAV (via zINSTREAM proxy for the
  infection verdict): **254 assertions**, clean logs,
  synthetic rows/objects/buckets cleaned, backend stopped, port 8080 free.
- **Open:** follow notifications/digests; profile moderation/reporting or
  reserved/impersonation handle policy; username rename history/redirects;
  verified badge semantics beyond the existing trusted-publisher badge;
  additional profile tabs/media (stories/highlights are out of scope); ads
  product policy, targeting/privacy, labeling and ad review for the reserved
  `PROMOTED` source; recommendation ranking beyond “followed first, then city
  newest-first” and feed de-duplication/viewed-state; follow of blocked/disabled
  accounts is read-time hidden and cleaned on block, but admin-block without a
  user block does not delete follow rows; profile data export/erasure covers
  profile fields/avatar/following but not third-party follower lists.

### P2-10 community comment photo defaults

- **Schema:** `V29__community_comment_photos.sql` adds
  `community_comment_photos` (`id`, `comment_id` FK `community_comments`
  cascade, `owner_id` FK `app_users` cascade, unique random `storage_key`,
  `mime_type` JPEG/PNG/WebP only, `size_bytes > 0`, `antivirus_checked_at`,
  `metadata_stripped`, `created_at`, ordered comment index + owner index) and
  adds nullable `quarantined_files.community_comment_id` (FK cascade) with the
  target-present check now accepting dog, lost-pet report, community post,
  avatar or community comment, plus a comment-quarantine index.
- **API:** `POST /api/v1/community/comments/{commentId}/photos` (authenticated
  `multipart file`, `upload-user` 30/h per user before validation/scan) accepts
  JPEG/PNG/WebP ≤10 MB by magic bytes, fails closed on AV outage (`503
  file_scan_unavailable`), rejects infection (`422 file_infected` + private
  quarantine `quarantine/<uuid>.<ext>`), strips EXIF/GPS/XMP/comments/trailing
  bytes losslessly, stores only sanitized bytes under a random private key and
  returns `201 {id,mimeType,sizeBytes,createdAt,downloadUrl,downloadUrlExpiresAt}`
  (5-minute signed URL default). Allowed only while the comment is
  `NEEDS_REVIEW`, or on a `PUBLISHED` `autoPublished` comment while its author is
  still trusted; otherwise `409 comment_photo_not_allowed`. Missing/foreign
  comment `404 comment_not_found`, max 2 photos per comment (`409
  comment_photo_limit_reached` on the third, checked under the comment row lock
  after inspection). `DELETE /api/v1/community/comments/{commentId}/photos/{photoId}`
  is author-only in any comment status (`204`; private object deleted after
  commit; missing/already deleted `404 comment_photo_not_found`, foreign/missing
  comment `404 comment_not_found`).
- **Moderation/visibility:** photos share the comment's moderation decision; the
  `COMMUNITY_COMMENT` moderation queue view includes ordered `photos` preview
  URLs, own comment list `GET /api/v1/community/comments/mine` includes photos in
  any status, and public comment lists (`GET /api/v1/community/posts/{postId}/comments`)
  include photos only for published comments of a published post alongside the
  public author summary (P2-9). Responses expose signed URLs and metadata only
  (no storage keys, original filenames, author emails/ids or photo owner ids).
  Blocks/reports/appeals/reactions/notifications continue to target the comment
  as a whole. Infected uploads create no photo row and are quarantined with
  `community_comment_id` (no other target); admin quarantine metadata lists
  `communityCommentId` without key/URL/filename and purge deletes the object.
- **Cleanup/export/erasure:** deleting a comment publishes
  `CommunityCommentDeletingEvent`; photo rows and quarantine rows cascade in
  PostgreSQL and private objects are removed after commit. Deleting a post
  publishes the comment event for each comment and cascades the same rows. A
  rejected comment keeps its photos visible to the author until comment
  deletion/appeal. Account erasure collects own comment-photo and comment
  quarantine objects plus objects from comments on the erased author's posts,
  deletes rows and removes objects after commit. `GET /api/v1/me/export` adds
  `communityCommentPhotos` (`commentId`, MIME/size, `metadataStripped`, AV
  timestamp, temporary signed link) without storage keys or filenames.
- **Frontend/tests/live:** `CommunityComments` adds an optional picker (up to 2
  JPEG/PNG/WebP files, ≤10 MB each, client count/size validation), sequential
  upload after comment creation with progress, partial-failure retry
  («Повторить загрузку фото»), signed photo grids via `PostPhotoGrid`, and
  `AuthorLink` summaries; «Мои комментарии» show comment photos with «Удалить
  фото N» and inline error recovery; `/moderation` comment cards preview photos
  with AV/EXIF hint. Playwright `tests/comment-photos.spec.ts` adds 3 scenarios
  (regular pending comment validation/partial retry/photo deletion retry;
  trusted immediate comment photos + feed comment photo display; moderation queue
  preview/empty-photo omission) → full suite **154 tests**.
  `CommunityCommentPhotosIntegrationTest` (2 Testcontainers PostgreSQL V29 +
  MinIO + stub AV tests) and
  `RateLimitIntegrationTest.communityCommentPhotosReuseUploadLimitBeforeFileValidation`
  → backend **117 tests**. Live check on real backend + PostgreSQL V29 +
  Mailpit/MinIO + real ClamAV (clean scans + outage fail-closed; zINSTREAM proxy
  injects `Eicar-Test-Signature FOUND` for the quarantine marker) passed **257
  assertions**: schema/constraints/indexes, invalid uploads, sanitized JPEG/PNG
  download from MinIO, pending/public/own/queue visibility, approval and append
  locks, two-photo limit, own delete + 404 signed URL, export links, trusted
  grant/revoke, rejected-comment lock/cleanup, outage `503` with no rows,
  infection quarantine/admin list/purge/comment-delete cleanup, post cascade
  cleanup, commenter erasure, post-author erasure (including commenter objects on
  the erased post), hashed-only upload buckets, clean logs with no
  PII/secrets/markers; synthetic rows/objects cleaned, backend stopped, port
  8080 free.
- **Open:** human media moderation/image classification beyond comment
  moderation + AV; thumbnails/compression/re-encoding (sanitized originals up to
  10 MB are served); adding photos from «Мои комментарии» after leaving the
  create form; replies/editing, alt text/order controls, per-photo
  reports/takedown (reports/blocks target the whole comment); rejected-comment
  media retention until deletion/appeal; CDN/caching for signed media URLs.

### P2-11 public author links outside community defaults

- **Scope/API:** public `author` summary `{username, displayName, avatarUrl,
  avatarUrlExpiresAt, trustedPublisher}` is embedded in `PlaceReviewResponse`
  (`POST /api/v1/places/{id}/reviews`, `GET /api/v1/places/{id}/reviews`,
  `GET /api/v1/places/{id}/reviews/me`), `PlaceCommentResponse`
  (`GET /api/v1/places/{placeId}/comments`, `GET .../comments/mine`,
  `POST .../comments`), `LostPetReportResponse` (`POST /api/v1/lost-pet-reports`,
  public feed/detail, `/mine`, close/extend/photo updates as returned) and
  `PublicDogResponse` (public card and city directory). The summary is loaded
  in batches through `AuthorDirectoryService.summariesForAuthors`; account UUIDs,
  emails, phones, cities, roles, trust sources, storage keys and owner ids are
  never included. Hidden/disabled/deleted profiles produce `author:null`; legacy
  API consumers and mocks without the field render the neutral «Пользователь
  Doghood» fallback.
- **Moderation/blocks/privacy:** moderation queue DTOs for place reviews, place
  comments, lost-pet reports and community content stay anonymous (no `author`
  field). Existing visibility rules are unchanged: blocks hide the corresponding
  review/comment/lost-pet/dog-card content mutually for authenticated viewers
  while guests still see public content with author links; admin-disabled
  authors' published content stays readable with `author:null` until separately
  moderated/cascaded; account erasure removes content as before and therefore
  removes its author link too. Public dog cards still expose no owner account
  id/email, notes, exact birth date or storage key.
- **Frontend:** `AuthorLink` (avatar/name/@handle/trusted badge) is rendered on
  `/places/{id}` review cards, `PlaceComments` public list, `/lost-pets` public
  feed cards, `/dogs` directory tiles and `/dogs/{id}` public card; all link to
  `/u/{username}` and fall back to the neutral label when author is absent or
  null. No guest write controls changed.
- **Tests/live:** `AuthorLinksIntegrationTest` (1 Testcontainers test with
  PostgreSQL V29 + MinIO + clean AV stub: review create/mine/public author and
  queue anonymity, trusted place comment author and public/own lists, lost-pet
  create/feed/detail/mine author and queue anonymity, public dog card/directory
  author, no private author fields, block hiding for viewer with guest author
  link, admin-disabled author `null` fallback, lost-author erasure) plus
  `PlacesModerationIntegrationTest` updated to expect the public summary on own
  review creation. Full backend `./mvnw -B verify` passed **118 tests**; new
  Playwright `tests/author-links.spec.ts` adds 2 scenarios (place review/comment
  author links + neutral fallback + `/u` profile navigation; lost-pet card +
  public dog directory/card author links + fallback) → full suite **158 tests**;
  lint/typecheck/build 0. Live check against real backend + PostgreSQL V29 +
  Mailpit/MinIO passed **228 assertions**: profile setup, review and
  place-comment author links via create/public/mine, moderation queue anonymity,
  lost-pet feed/detail/mine author links + queue anonymity, public dog
  card/directory author links, block hiding with guest visibility, admin-blocked
  author fallback, lost-pet author erasure, hashed-only buckets, clean logs with
  no PII/tokens; synthetic rows cleaned, backend stopped, port 8080 free.
- **Open (P2-11):** follow notifications/digests; place photos and place-comment
  reactions; comment threading/editing; reactions on other content types;
  report/profile flows from an author link; recommendation/ads product policy
  (`PROMOTED` reserved); admin-disabled author content policy (currently
  visible with neutral fallback). Follower/following lists were added later in
  P2-12. Public author handles/display names/avatars are intentionally public;
  authors must avoid personal data in handles and display names.

### P2-12 follower/following list defaults

- **API:** `GET /api/v1/profiles/{username}/followers?limit=&offset=` and
  `GET /api/v1/profiles/{username}/following?limit=&offset=` are public GETs
  (optional viewer token, `public-read` rate limit) returning
  `{items:[{author, following, self}], total, limit, offset}`. `author` is the
  existing public summary (username/display name/signed avatar/trusted badge;
  no account id/email/storage key); `following` is whether the viewer follows
  the listed author; `self` marks the viewer's own account. Ordering is newest
  follow first; `limit` 1..50 default 20, `offset` 0..10000, invalid
  `400 invalid_filter`; hidden/missing target profile `404 profile_not_found`.
- **Visibility:** only public accounts are listed: deleted/disabled profiles and
  accounts hidden from an authenticated viewer by mutual blocks are excluded
  before `total`/paging via `summariesForAuthors` and
  `BlockVisibilityService.hiddenAuthorIds`; guests see all public accounts.
  Profile counters remain raw follow totals (disabled rows may be counted but
  omitted from lists). No schema/migration change. Follow rows continue to be
  removed on block creation and account erasure.
- **Frontend/tests/live:** profile counters on `/u/{username}` link to new
  `/u/{username}/followers` and `/following` pages (`AuthorRelationsList`) with
  loading/error/retry, empty state, pagination «Показать ещё», `AuthorLink`
  rows, guest login hint, self badge «Это вы» and inline follow/unfollow with
  pending/localized error/success states. Playwright
  `tests/author-follow-lists.spec.ts` adds 2 scenarios (guest error/retry,
  pagination and empty next list + profile navigation; signed-in flags,
  unfollow, follow error retry and self row) → full suite **162 tests**.
  `AuthorLinksIntegrationTest` adds a second Testcontainers test (disabled
  follower filtering, paging/validation, guest/viewer/self flags, unfollow,
  block hiding with guest visibility, admin-disabled target 404) → backend
  **119 tests**. Live check against real backend + PostgreSQL V29 + Mailpit/
  MinIO passed **156 assertions**: profile setup, follows, disabled
  follower filtering, paging/validation, guest/viewer/self flags, unfollow,
  block hiding with guest visibility, admin-disabled target 404, hashed-only
  `public-read` buckets, clean logs with no PII/tokens; synthetic rows cleaned,
  backend stopped, port 8080 free.
- **Open:** follow notifications/digests; private-account mode (lists are
  public by design now); mutual-follower badges, search/sorting beyond
  newest-follow order; SQL-side visibility filtering/paging optimization for
  very large follow graphs; list export of third-party follower data (not
  included); promoted/ad entries in lists.

### P2-13 moderated place photo defaults

- **Schema:** `V30__place_photos.sql` adds `place_photos` (`id`, `place_id` FK
  places cascade, `author_id` FK app_users, unique random `storage_key`,
  `mime_type` JPEG/PNG/WebP, `size_bytes > 0`, `antivirus_checked_at`,
  `metadata_stripped`, moderation status `NEEDS_REVIEW`/`PUBLISHED`/`REJECTED`
  with state/published-after-creation checks, `moderated_by/at`,
  `rejection_reason`/`comment`, `created_at/updated_at`, place/queue/author
  indexes), adds `quarantined_files.place_id` (FK places cascade, target-present
  check now also accepts place) and extends moderation action/target/appeal
  checks with `PLACE_PHOTO`, `PLACE_PHOTO_PUBLISHED/REJECTED` and
  `PLACE_PHOTO_APPEAL_UPHELD/OVERTURNED`.
- **API:** `GET /api/v1/places/{placeId}/photos?limit=&offset=` (public,
  `public-read` rate limit, published newest first, default limit 12 max 50,
  offset 0..10000, invalid `400 invalid_filter`, hidden/missing place `404
  place_not_found`; signed URL/metadata only), `GET .../photos/mine`
  (authenticated own photos any status), `POST .../photos` (authenticated
  `multipart file`, `upload-user` 30/h before validation/scan; JPEG/PNG/WebP
  ≤10 MB, fail-closed AV `503 file_scan_unavailable`/`422 file_infected` +
  quarantine under `place_id`, lossless EXIF/GPS/comment stripping; `201` photo
  in `NEEDS_REVIEW` with signed URL; demo `409 place_photo_not_allowed`, max 6
  active pending+published per place `409 place_photo_limit_reached`, hidden/
  missing `404 place_not_found`) and `DELETE .../photos/{photoId}` (author-only
  any status `204`, private object removed after commit; foreign/missing `404
  place_photo_not_found`). All photos are pre-moderated (no trusted bypass);
  queue `type=PLACE_PHOTO` previews `placePhoto {photoId, placeId, placeName,
  photo}`; `POST /api/v1/moderation/place-photos/{id}/approve|reject` audit and
  notify the author; repeat decision `409 moderation_conflict`. Appeals use
  `POST /api/v1/appeals` `targetType=PLACE_PHOTO` (single appeal within 14 days),
  admin appeals show «Фото места» and overturn publishes.
- **Cleanup/export/erasure:** infected uploads create no photo row and are
  quarantined against `place_id` (admin quarantine lists `placeId` without
  key/path/filename; purge deletes object). `GET /api/v1/me/export` adds
  `placePhotos` (place id, MIME/size, moderation status, metadataStripped, AV
  timestamp, temporary signed URL). Author erasure deletes own place photos/
  quarantine rows and objects; erasing a suggested place owner with no reviews
  deletes places and cascades photos/quarantine rows and their objects (captured
  before deletion). Place deletion has no public API outside erasure/cascade.
- **Frontend/tests/live:** `PlacePhotos` on non-demo `/places/{id}` (public
  gallery loading/error/retry/empty + guest login hint; authenticated upload
  picker with client ≤10 MB check/AV hints and error; own photo cards with
  status badges, pending/published hints, rejected reason + appeal form and
  «Удалить фото» inline error retry). `/moderation` adds «Фото мест» filter/
  cards with signed preview and «Опубликовать фото»; `/admin` publications/
  appeals/audit/quarantine labels cover place photos. Playwright
  `tests/place-photos.spec.ts` 4 scenarios ×2 → full suite **170 tests**;
  `PlacePhotosIntegrationTest` 2 Testcontainers tests → backend **121 tests**.
  Live check against real backend + PostgreSQL V30 + MinIO + real ClamAV
  (zINSTREAM proxy injecting `Eicar-Test-Signature FOUND`) passed
  **158 assertions**: V30 schema/indexes, validation, sanitized
  JPEG/PNG download, pending/public/own/queue visibility, approve/reject/appeal
  overturn, 6-photo limit + slot reuse, delete object removal, export links,
  infected quarantine/admin list/purge, uploader erasure and place-owner erasure
  cascade of photos/quarantine/objects, hashed-only buckets, clean logs with no
  PII/tokens/markers; synthetic rows/objects cleaned, backend stopped, port 8080
  free.
- **Open:** photos inside the place-suggestion creation flow; reports/blocks/
  author links/reactions on place photos; photo editing/reordering/primary photo;
  thumbnails/compression/CDN; separate human media-moderation queue; 6-photo
  limit is count-checked without a place row lock (simultaneous uploads can
  exceed by a small race); rejected photos stay visible to the author until
  deletion/appeal.

Per `Doghood_OpenCode_Master_Prompt_2026.md`: if requirements conflict, stop and
ask; unresolved product details are recorded here as `OPEN QUESTION`.
