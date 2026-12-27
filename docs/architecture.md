# Architecture (ADR-0001, accepted for slice 0; updated for D1 mobile design refresh)

## Shape

Modular monolith: one Spring Boot application, one PostgreSQL+PostGIS database,
one S3-compatible bucket, one Next.js PWA. No microservices in MVP.

## Agreed product direction (Dec 2026)

The product owner resolved questions #1–#18 and set priorities; the binding
decision log is in [open-questions.md](open-questions.md). Architecture impact:

- **Launch:** Новосибирск first; Москва, Санкт-Петербург and Красноярск stay test
  cities; open all of Russia later. **P3-1** adds `cities.is_launch_city`
  (partial unique index, single launch city = Новосибирск), exposes
  `isLaunchCity` in city responses and shows «Пилотный город» in the picker;
  **P3-2** adds the ADMIN-only `POST /api/v1/admin/places/import` workflow:
  real place candidates become PENDING suggestions + hidden NEEDS_REVIEW cards
  in the launch city, attributed to the importing ADMIN, with nullable
  `source_name`/`source_reference` (on `places` and `place_suggestions`) and
  `place_suggestions.imported_at` (`V32__place_import.sql`); approval/rejection
  stays in the existing moderation queue and audit (`PLACE_APPROVED`/
  `PLACE_REJECTED`). **P3-3** adds `application-prod.properties` (Springdoc
  off), `LaunchReadinessService` (15 effective-config checks without returning
  secrets), `ProductionReadinessGuard` (active only in `prod`; fails startup
  with failed ids only), ADMIN-only `GET /api/v1/admin/launch-readiness` and
  `/admin` «Готовность», `.env.production.example`, and
  `DOG_CORS_ALLOWED_ORIGINS`. **P3-4** adds `scripts/ops/*.mjs` local/staging
  backup + restore-drill tools for PostgreSQL (custom dump + checksum/manifest,
  temp-DB restore verification and cleanup) and compose MinIO (bucket tar +
  content fingerprint drill), with the production managed-PITR/S3 runbook in
  `docs/operations.md`. **P3-5** adds baseline security headers in
  `SecurityConfig` (API: nosniff, frame deny, no-referrer, permissions policy,
  HSTS on secure requests) and `frontend/next.config.ts` (nosniff, frame deny,
  strict-origin-when-cross-origin, permissions policy, COOP), tests plus the
  engineering self-audit/open-items document `docs/security-release-audit.md`
  (no blocking CSP yet; TLS/CSP/edge, backend SCA, legal and pen-test remain
  external). **D1 design refresh** adds `design-system/tokens.css` light/dark
  token sets, `design-system/redesign.css`, `lib/theme-store.tsx` + pre-paint
  theme script, `/settings` (gear icon on own public profile and `/profile`;
  theme picker, password change via `PATCH /api/v1/me/password` with
  `change-password-user` rate limit and other-session revocation, notifications
  and account links), floating glass bottom nav, redesigned home, seamless
  community feed, profile and shared component language across all pages
  (`docs/design-system.md`). Real place-base content and live production
  operations are tracked in `docs/launch-readiness.md`.
- **Sale-readiness stage (2026-12-27):** `V33` adds lost/found `event_at` and
  public-active `contact` plus `q` search over pet name/description/area;
  `V34` adds hashed single-use `password_reset_tokens`,
  `POST /api/v1/auth/forgot-password` (generic 202, IP+email limits) and
  `POST /api/v1/auth/reset-password` (all sessions revoked); `V35` adds
  reminder `category`/`details`/`assignee_user_id` for the `/care` calendar and
  household assignment (owner or current household member only). The public
  `/rules` page and links cover moderation/reporting/blocking rules. `/map`
  has an opt-in lost-pet layer using approximate report coordinates;
  `/offline` is cached by `sw.js` (`doghood-shell-v3`). Production packaging
  (Dockerfiles, `docker-compose.prod.example.yml`, Caddy example, smoke
  script), SBOM/licence registries and sale/legal drafts live alongside the
  existing `docs/operations.md`, `docs/SALE_READINESS.md` and
  `docs/PRODUCT_AUDIT.md`.
- **Maps (P1):** OpenStreetMap tiles + compatible geocoder behind adapters, with
  attribution and a pre-launch coverage/cost/licence check; no vendor tied to the
  place domain model.
- **Moderation/admin (P0):** new publications are pre-moderated with up to a
  24 h SLA, rejection reason and appeal flow; a separate admin panel manages
  users, moderators, reports, publications, blocks and the audit journal.
  Changed in P2-3: users with the trusted-publisher flag bypass pre-moderation
  for community posts, lost pets, place reviews and place suggestions; the flag
  is granted manually by ADMIN or automatically after email+phone verification,
  and revocable by ADMIN even with verified phone/email. Follow-up: `MODERATOR`
  and `ADMIN` roles automatically carry the effective trusted flag
  (`TrustSource.ROLE`, derived at read and never persisted); role-trusted
  accounts reject manual trust changes, demotion removes role-only trust, and
  public/own profile, moderation bypass, export and admin user projections all
  use the effective value. P2-4 applies the same
  rule to comments on community posts: regular comments are pre-moderated
  (queue/reject/appeal), trusted comments publish immediately.
- **Auth & accounts (P0):** email + password with email confirmation; optional
  phone verification for trusted status now runs through the free Telegram bot
  contact-sharing flow (P2-7; legacy email-code test mode disabled by default;
  SMS fallback later); account
  deletion and data export; personal data deleted within 30 days except legally
  required retention.
- **Files (P0):** 10 MB limit, format checks, antivirus scanning, EXIF location
  stripping, private medical documents; private content media moderation.
- **Abuse protection (P0):** rate limiting and anti-spam; public read of allowed
  materials, publishing only after authentication.
- **Notifications (P1):** Push + email with configurable topics (reminders, lost
  pets, moderation, community activity) — implemented in P1-3: VAPID Web Push
  (`aes128gcm`) through a retrying outbox + transactional email, per-topic
  permissions, reminder scheduler and moderation/appeal/lost-pet/community
  events; production VAPID contact/SMTP provider and automatic SLA escalation
  remain open.
- **Lost pets (P1 evolution):** implemented in P1-4: 30-day expiry + one-time
  +30-day extension, private AV/EXIF-stripped photos for found/no-profile dogs
  (moderator preview + quarantine), P0-2 complaints, author close after found and
  city-local notifications; radius targeting remains open (no user coordinates
  stored).
- **Public dog cards (P1):** implemented in P1-5: owner opt-in only,
  city-scoped directory with name/breed/sex search, `PUBLIC_DOG_CARD` reports in
  the shared admin queue and dedicated `public-dog-search`/`public-dog-card`
  anti-scraping limits; private, blocked-owner and hidden cards are
  indistinguishable 404s. No nationwide listing, full-text ranking or CAPTCHA/
  edge WAF yet.
- **Community (P2 evolution):** city feed stays. Implemented: reports
  (P0-2/P1-5), notifications (P1-3), **P2-1/P2-2 user-level blocking** across
  community posts, lost-pet reports, place reviews and public dog cards (mutual
  hiding in feeds/details/review lists/directory/notifications, `/blocks`,
  export/erasure), **P2-3 trusted publishers** (admin/phone-email trust flag
  with instant publication across posts, lost pets, reviews and places), P2-4
  comments, P2-5 reactions, P2-6 place comments, P2-7 Telegram-bot phone
  verification and **P2-8 post photos** (up to four private, AV-scanned,
  EXIF/GPS-stripped images per post shown through signed URLs; appended only
  while pending or by a currently trusted author of an auto-published post;
  author deletion; moderation previews), and **P2-9 author profiles/follows/personal
  feed** (unique lowercase `@username`, display name, bio, private AV-scanned
  avatar, public profile + published post grid, follow/unfollow, public
  follower/following lists via `AuthorDirectoryService.listFollowers/listFollowing`
  and `PublicProfileController` with visible-account filtering, viewer
  `following`/`self` flags and paging, author summaries on community
  posts/comments, `feed=for-you` with followed posts first and city
  recommendations second, reserved `PROMOTED` source for future ads), and
  **P2-10 comment photos** (up to two private, AV-scanned, EXIF/GPS-stripped
  images per community comment, shared comment moderation decision, queue
  previews, author deletion and quarantine/export/erasure cleanup), and
  **P2-11 public author links outside community** (the same public `author`
  summary on published place reviews/comments, lost-pet reports and opt-in
  public dog cards, linking to `/u/{username}`, neutral fallback for
  hidden/disabled/deleted profiles, anonymous moderation queues), and **P2-12
  follower/following lists** (`/api/v1/profiles/{username}/followers|following`
  and `/u/{username}/followers|following` public pages with visible-only
  filtering, viewer `following`/`self` flags, inline follow/unfollow and
  paging), and **P2-13 moderated place photos** (pre-moderated JPEG/PNG/WebP
  photos on published non-demo places, max 6 active, signed URLs, reject/appeal/
  overturn, quarantine target `place_id`, export/erasure/cascade cleanup). Still
  P2: reactions on other content types and follow notifications; separate
  groups and private messages are not needed now.
- **Storage:** S3-compatible cloud storage with private files and backups
  (provider/backup policy still to configure).

Priority order: **P0** email confirmation, moderation/admin panel, file
security, account deletion/export, rate limiting/anti-spam; **P1** maps, family
access, push+email notifications, improved lost-pet reports, public card
discovery; **P2** community comments/reactions/photos/author profiles/blocking/
reports (P2-8 adds post photos; P2-9 adds author profiles/follows/personal
feed; P2-10 adds comment photos; P2-11 adds author links on reviews, place
comments, lost pets and dog cards; P2-12 adds follower/following lists; P2-13
adds moderated place photos), place comment replies/editing, more cities.
P0-1 (email confirmation + email
outbox), P0-2 (moderation SLA/reasons/appeals, reports, account blocks and
the admin panel with audit journal), P0-3 (pre-storage ClamAV scanning,
EXIF/GPS metadata stripping and private quarantine), P0-4 (irreversible
account deletion with anonymized tombstones and JSON data export with temporary
attachment links) and P0-5 (PostgreSQL-backed fixed-window rate limiting with
hashed identifiers and public read access to published/opt-in content) are
implemented; all five P0 slices are complete, P1-1 maps (Leaflet + configurable
OSM tile URL + cached/throttled Nominatim-compatible geocoder proxy), P1-2
family access (email invitations + OWNER/FAMILY_ADMIN/MEMBER permissions on
shared dogs) and P1-3 notifications (per-topic email/Web Push preferences,
VAPID subscriptions/outbox, reminder/moderation/lost-pet/community events),
P1-4 lost-pet improvements (one-time +30-day extension, private report photos
with AV/EXIF/quarantine, complaints, closing, city-local alerts), P1-5 public
dog card discovery (V19 city-scoped opt-in directory, `PUBLIC_DOG_CARD` reports
in the admin queue and dedicated search/card rate limits), P2-1 user-level
blocking (`V20__user_blocks.sql`, mutual community feed/notification hiding,
`/blocks`, `block-user` rate limit, export/erasure) and P2-2 cross-section
blocking (`V21__cross_section_blocking.sql`; target authors of lost-pet reports,
place reviews and public dog cards; hide them mutually in lost-pet feeds/detail,
review lists/ratings, card directory/direct links and lost-pet notifications)
and P2-3 trusted publishers (`V22__trusted_publishers.sql`, `PublisherTrustService`, instant auto-publication with
`auto_published=true`, admin grant/revoke audit; phone verification now via the
P2-7 Telegram bot, legacy email-code test mode disabled by default), P2-4 community comments
(`V23__community_comments.sql`, top-level comments on published posts with
pre-moderation, trusted bypass, queue/appeals, reports, blocking, post-author
notifications and export/erasure) and P2-5 reactions (`V24__community_reactions.sql`,
`SUPPORT`/`PAW` reactions on published posts/comments with atomic idempotent
set/switch/remove, block-aware aggregated counts, `community-reaction-user` rate
limit, export/erasure cleanup and no moderation/notifications) and P2-6 place
comments (`V25__place_comments.sql`, top-level comments on published non-demo places with pre-moderation/trusted
bypass, queue/appeals, reports/blocking, export/erasure and newest-first public
lists) and P2-7 Telegram-bot phone verification (`V26__telegram_phone_links.sql`,
one-time hashed deep-link tokens, Telegram webhook + `request_contact`
phone sharing, `TelegramBotClient` Bot API replies, legacy email-code test mode
disabled by default) and P2-8 community post photos (`V27__community_post_photos.sql`,
private `community_post_photos`, 4-per-post limit, fail-closed AV + lossless
EXIF/GPS stripping, moderation previews, author deletion, quarantine target
`community_post_id`, export/erasure/cleanup) and P2-9 author profiles/follows/
personal feed (`V28__author_profiles_and_follows.sql`, owner profile fields,
private `profile_avatars`, `author_follows`, avatar quarantine target,
`feed=for-you`, export/erasure cleanup) and P2-10 community comment photos
(`V29__community_comment_photos.sql`, private `community_comment_photos`,
2-per-comment limit, fail-closed AV + lossless sanitization, moderation
previews, author deletion, quarantine target `community_comment_id`,
export/erasure/cleanup) and P2-11 public author links outside community
(`AuthorDirectoryService` summaries embedded in `PlaceReviewResponse`,
`PlaceCommentResponse`, `LostPetReportResponse` and `PublicDogResponse`, same
`/u/{username}` profile link, hidden profiles yield `author:null`, moderation
queues stay anonymous) and P2-12 follower/following lists
(`AuthorDirectoryService.listFollowers/listFollowing` + `AuthorListPageResponse`
in `PublicProfileController`; visible public accounts only, viewer
`following`/`self` flags, newest-follow order, paging, block/disabled filtering,
guest reads and inline follow/unfollow UI) and P2-13 moderated place photos
(`V30__place_photos.sql`, `placephotos` module/controller/service, moderation
queue `PLACE_PHOTO`, appeals/audit, quarantine target `place_id`, export/
erasure/place cascade). All five
planned P1 slices are complete and P2-1/P2-2/P2-3/P2-4/P2-5/P2-6/P2-7/P2-8/P2-9/P2-10/P2-11/P2-12/P2-13 are implemented;
remaining items are radius-based lost-pet alerts, an SMS fallback, reactions on
other content types, follow notifications and the rest of the P2 growth items.

## Boundaries

Implemented:

- `identity` — opaque bearer sessions (SHA-256 token hashes), Spring Security,
  operational user roles (`USER`, `MODERATOR`, `ADMIN`) and the searchable city
  directory. P0-1 (`V11__email_verification.sql`) adds email confirmation:
  registration creates an unverified account, stores only the SHA-256 hash of a
  single-use 32-byte token (`email_verification_tokens`, TTL 24 h default),
  queues the verification email in `email_outbox` inside the same transaction
  and returns `201 {email, verificationSent:true}` with no session. `POST
  /api/v1/auth/login` checks the password first and returns `403
  email_not_verified` until confirmed; session lookup rejects unverified users.
  `POST /api/v1/auth/verify-email` marks email verified and returns a normal
  session; `POST /api/v1/auth/resend-verification` always returns `202` for
  valid email format while only queuing a new link for an unverified account
  after a 60 s cooldown, invalidating older unused tokens. P0-2
  (`V12__moderation_admin.sql`) adds account block fields
  (`blocked_at/blocked_by/block_reason`) with a consistency check; blocked
  accounts (`enabled=false`) are rejected by session lookup, login returns
  `403 account_blocked` after a correct password, and blocking revokes all
  sessions (`AuthSessionRepository.revokeAllForUser`). `ADMIN` role stays
  non-assignable via API. P0-4 (`V14__account_lifecycle.sql`) adds
  `app_users.deleted_at`: deleted accounts become non-personal tombstones
  (`deleted+<uuid>@deleted.invalid`, random BCrypt hash, role `USER`,
  `enabled=false`, block fields `account_deleted`) while keeping the row id for
  foreign keys and anonymized audit/moderation history; the original email is
  freed for registration.
  `V7__russian_cities.sql` seeds the four featured test cities
  (Москва, Санкт-Петербург, Новосибирск, Красноярск) plus all 1116 cities of
  Russia from `hflabs/city` (Wikipedia list, CC BY-SA 4.0), with normalized
  region labels, coordinates and IANA time zones. `City` responses include
  `region`; the city list is searched server-side with escaped `ILIKE`.
  P2-3 (`V22__trusted_publishers.sql`) adds optional phone verification
  (`phone_e164`/`phone_verified_at`, unique partial index,
  `phone_verification_codes` for the legacy email-code test mode, disabled by
  default since P2-7) and the `trusted_publisher` flag
  (`trusted_source` MANUAL/PHONE_EMAIL, `trusted_at`, `trusted_by`) with
  constraints. `identity.phone.PhoneVerificationService` normalizes E.164 input,
  enforces `phone-code-user`/`phone-code-phone`, verifies codes and auto-grants
  `PHONE_EMAIL` trust when email is verified; `AuthService.verifyEmail` calls
  the same grant path (via `AppUser.verifyEmail`). `PublisherTrustService`
  exposes read-only trust checks to publishing services.
  `identity.telegram` (P2-7, `V26__telegram_phone_links.sql`) adds the free
  Telegram-bot flow: `TelegramPhoneService` issues one-time deep-link tokens
  (only SHA-256 hashes stored in `telegram_phone_links`, TTL 10 min, one pending
  link per user), binds `/start <token>` to a numeric Telegram user/chat id and
  verifies a `request_contact` contact whose `user_id` equals the sender,
  enforcing `phone-code-phone` and phone uniqueness before calling
  `AppUser.verifyPhone`; `TelegramWebhookService` parses Bot API updates and
  validates `X-Telegram-Bot-Api-Secret-Token` in constant time; replies go
  through `TelegramBotClient` (`TelegramBotApiClient` posts `sendMessage` to
  `DOG_TELEGRAM_API_BASE_URL` with the bot token in the URL; empty token/username
  disables the flow with `503 telegram_unavailable`). The legacy email-code
  endpoints return `503 phone_test_mode_disabled` unless
  `doghood.phone.test-email-delivery-enabled=true` (tests/local diagnostics).
- `owner` — P2-11 makes `AuthorDirectoryService.summariesForAuthors` the shared
  public profile-summary port used by `reviews` (`PlaceReviewResponse`),
  `placecomments` (`PlaceCommentResponse`), `lostpets`
  (`LostPetReportResponse`) and `pets` (`PublicDogResponse`, including the
  opt-in directory). Summaries include only public username/display name/avatar/
  trusted badge and are omitted (`null`) for deleted/disabled profiles; the
  services never read owner-profile tables or expose account ids/emails. P2-9
  author profiles (`V28__author_profiles_and_follows.sql`):
  `owner_profiles` gains unique normalized `username` (existing rows backfilled
  as `user_<12 hex>`, new rows generated uniquely), optional `display_name`/
  `bio`/`profile_updated_at`; `profile_avatars` stores private AV/exif-checked
  avatars; `author_follows` stores unique one-way follower/followee pairs with
  a no-self check. `OwnerProfileService` handles `/api/v1/me`, onboarding/city
  and `PATCH /api/v1/me/profile` plus avatar PUT/DELETE with rate limits;
  `ProfileAvatarService` mirrors the shared AV/EXIF/quarantine pipeline and
  deletes replaced avatars after commit; `AuthorDirectoryService` resolves
  public profiles by username, hides deleted/disabled/blocked profiles behind
  `404 profile_not_found`, computes counters, enforces `follow-user` and
  deletes follows both ways on `UserBlockedEvent`; `community.PublicProfileController`
  combines it with published community posts/grid. Public DTOs expose no
  account UUID/email/phone/city/role/trust source.
- `notifications.email` — transactional email port (`EmailGateway`)
  implemented by `SmtpEmailGateway` (Spring Mail, configurable SMTP provider;
  Mailpit locally) plus `EmailOutboxService`, `EmailOutboxMessage` and a
  scheduled `EmailOutboxDispatcher` (default every 5 s) that delivers pending
  rows, retries failures up to 5 attempts and clears the body after a
  successful send. The mail health indicator is disabled by default so SMTP
  availability is not part of `/actuator/health`. Besides verification and
  household-invitation mail, it now delivers topic notification emails from
  P1-3 through the same transactional outbox.
- `notifications` — P1-3 topic preferences and Web Push. `V17__notifications.sql`
  adds `notification_preferences`, `push_subscriptions`, `push_outbox` and
  `reminders.last_notified_due_at`. `NotificationController` exposes
  `/api/v1/notifications/settings`, `/preferences` and `/push/subscriptions`
  (authenticated, no-store settings, `notification-settings-user` rate limit);
  `NotificationSettingsService` validates HTTPS allowlisted push endpoints and
  P-256/16-byte keys, enforces the 10-device cap and transfers endpoints without
  stale queued pushes. `NotificationDeliveryService` checks per-topic email/push
  preferences and enqueues into `email_outbox`/`push_outbox`. `NotificationService`
  builds moderation/appeal, city lost-pet/community and reminder messages;
  `ReminderNotificationScheduler` + `ReminderNotificationProcessor` lock due
  reminders and set `last_notified_due_at`; `PushDeliveryService`/`PushOutboxDispatcher`
  send VAPID+`aes128gcm` payloads with retry/gone handling via `WebPushGateway`
  and `WebPushCrypto` (JDK 21 crypto only). `PushProperties` allows empty VAPID
  keys so email works while push returns `503 push_unavailable`. Account erasure
  removes preference/push rows; export includes `notificationPreferences` without
  push secrets. The module owns push tables and reads identity users/cities,
  owner-profile city, dog/household recipients and reminder rows; other modules
  call its event facade.
- `owner-profile` — owner profile, city/locale onboarding and later city change.
  `OwnerProfileResponse` includes `emailVerified` for the owner's own profile.
- `household` — P1-2 family access (owner-managed sharing of a user's dogs).
  `HouseholdMember`/`HouseholdInvitation` (`V16__household_access.sql`):
  `household_members` stores invited member roles `FAMILY_ADMIN`/`MEMBER`
  (owner implicit via `dogs.owner_id`); `household_invitations` stores
  normalized invitee email, role, single-use SHA-256 token hash, status
  `PENDING/ACCEPTED/DECLINED/REVOKED/EXPIRED`, TTL and partial unique pending
  index. `HouseholdService` validates/limits invites, queues invitation email
  through `EmailOutboxService` (raw token only in email body; configurable
  `DOG_HOUSEHOLD_INVITE_TTL`/`_URL_BASE`), supports preview/accept/decline,
  owner revoke/role change/member removal and overview `{members, invitations,
  sharedWithMe}`; all mutations scoped by owner id. Invites use new
  `household-invite-user` rate-limit rule. `HouseholdController` exposes
  `/api/v1/household/**` (authenticated by default). The module depends on
  `identity` users/tokens and `notifications.email`; it does not depend on
  `pets` (pets reads `HouseholdMemberRepository` through `DogAccessService`).
- `pets` — owner/household dog CRUD, optional profile photo, opt-in public dog
  card and city-scoped public directory (P1-5: `DogRepository` searches only
  `public_profile=true` dogs of active, non-deleted, onboarded owners in the
  requested city with escaped name/breed `ILIKE` and optional sex; direct card
  and directory share the opaque 404/hidden behavior). `DogAccessService` is the central server permission port: read access =
  owner or any household member; write (edit profile/photo/health/reminders) =
  `OWNER`/`FAMILY_ADMIN`; owner-only = visibility/delete/household management;
  unknown/foreign dogs 404, known shared dog without role 403 `forbidden`.
  `DogService` lists own + household-shared dogs and returns `accessRole` in
  `DogResponse`; `DogPhotoGateway` checks dog access for photo URLs.
- `attachments` — private S3-compatible storage, upload signature/size checks,
  pre-storage antivirus scan + metadata sanitization (P0-3), signed download
  URLs, cleanup on replace/delete. Only sanitized bytes are persisted; original
  filenames/client MIME types and metadata are never stored or returned.
  `AttachmentService` stores `owner_id` as the dog owner (so family-admin uploads
  belong to the household's dog and survive member account deletion) and checks
  dog read/write access via `DogAccessService` for uploads, photo URLs and
  health attachment downloads; foreign users still receive
  `404 attachment_not_found`.
  `DogPhotoGateway`/health attachment flows enforce dog access before reading:
  profile photos and health attachments are separated by `AttachmentPurpose`.
- `filesecurity` — `AntivirusScanner` port with `ClamAvAntivirusScanner` (TCP
  INSTREAM, default `doghood.files.antivirus.mode=clamav`, fail-closed on
  errors/timeouts/EOF) and an explicit `DisabledAntivirusScanner` for
  tests/diagnostics only; `FileMetadataSanitizer` validates and strips JPEG/PNG/
  WebP (lossless JPEG segment filtering, PNG CRC/ancestry policies, WebP
  EXIF/XMP/ICC removal and VP8X flag clearing; PDF byte-for-byte with `%PDF-`
  check); `QuarantineService`/`QuarantinedFile` (`V13__file_security.sql`)
  isolate infected raw uploads under `quarantine/<uuid>.<ext>` in the same
  private bucket with metadata-only admin listing and audited purge; objects are
  deleted after commit and on dog, lost-pet report, community post or community
  comment deletion (`quarantined_files.community_post_id` added in V27,
  `community_comment_id` added in V29), and isolated avatar
  quarantine rows (`avatar_user_id`, V28) are deleted with the account.
  `attachments` adds
  `antivirus_checked_at`/`metadata_stripped`; no download URL exists for
  quarantine. S3 client retries transient transport failures for bucket/put.
- `health` — private household health journal entries with optional attachments
  (read for all household roles; create/delete for `OWNER`/`FAMILY_ADMIN`).
- `reminders` — city-time-zone reminders, recurrence and completion history
  (list for all household roles; create/delete for `OWNER`/`FAMILY_ADMIN`;
  completion for any role including `MEMBER`).
- `places` — fixed category taxonomy, place cards, controlled attributes,
  PostGIS nearby search (`V5__places.sql`) and place suggestions
  (`V6__suggestions_reviews_moderation.sql`). Uses `geography(Point,4326)` with a
  GIST index for `ST_DWithin`/`ST_Distance`; `pg_trgm` GIN indexes support
  escaped `ILIKE` name/address search. The domain model has no map-vendor
  dependency. Suggestions are created in the owner's profile city as
  `NEEDS_REVIEW` cards with a `PENDING` suggestion record. Five explicitly demo
  places are seeded idempotently only into the Москва test city when
  `doghood.places.demo-fixtures-enabled` (env `DOG_PLACES_DEMO_FIXTURES`) is true.
  The backend default is `false` (decision #7: no fabricated places in
  production); local development opts in with `DOG_PLACES_DEMO_FIXTURES=true`.
  When false they are not seeded and any existing demo rows stay hidden from
  public search/detail. P3-2 adds `PlaceInputValidator` (shared suggestion/
  import validation), `PlaceImportService` and the ADMIN-only
  `POST /api/v1/admin/places/import` endpoint: it validates `sourceName`/
  `sourceReference` and 1..100 place rows, targets the single launch city
  (`CityRepository.findByLaunchCityTrue`), skips exact duplicates (same city,
  category, trimmed case-insensitive name + address, within the batch or
  against existing rows) under a transaction-scoped PostgreSQL advisory lock,
  and creates only `PENDING` suggestions + hidden `NEEDS_REVIEW` places
  (`source=MODERATOR_IMPORT`, no `lastVerifiedAt`) attributed to the importing
  ADMIN. It never auto-publishes and does not fabricate missing fields. On
  approval `PlaceSuggestionService` carries the suggestion's source attribution
  onto the place and publishes it as `MODERATOR_VERIFIED`; rejection keeps it
  hidden. Moderation queue place views and public place detail expose
  `sourceName`/`sourceReference` (never importer identity/email).
- `reviews` — `PlaceReview` (rating 1–5, text 10–2000, one per user per place)
  with `NEEDS_REVIEW`/`PUBLISHED`/`REJECTED` moderation states, public read of
  published reviews with average rating, and the author's own review endpoint.
  It checks place visibility through `PlaceService.getReviewTarget` instead of
  reading place repositories. Demo places cannot be reviewed.
- `moderation` — unified oldest-first queue over pending suggestions, reviews,
  place comments, lost-pet reports, community posts and community comments (native SQL union with
  stable paging; P2-4 adds `COMMUNITY_COMMENT` with a comment view carrying
  `postId`/`postPreview`/`body`; P2-6 adds `PLACE_COMMENT` with a view carrying
  `placeId`/`placeName`/`body`; P2-8 adds signed photo previews to the
  `COMMUNITY_POST` view, P2-10 adds them to the `COMMUNITY_COMMENT` view and
  P3-2 adds import `sourceName`/`sourceReference` to `PLACE_SUGGESTION` views
  without importer identity),
  approve/reject decisions that call the owning services in one transaction, and
  an append-only `moderation_actions` audit table (actor id, action code,
  target type/id, structured details, timestamp). P0-2 adds 24 h SLA fields
  (`slaDueAt`/`overdue`, configurable via `doghood.moderation.sla-hours`),
  mandatory rejection reason (`ModerationRejectionReason` vocabulary) + optional
  comment stored on each publication, author appeals
  (`moderation_appeals`, one per publication, 14-day window by default),
  up/down decisions with `AppealService` (overturn calls the owning service to
  publish; `UPHELD` keeps rejection) and `AuditLogService`. `AppealController`
  serves `POST /api/v1/appeals` and `GET /api/v1/appeals/mine`. Queue/decision
  endpoints are restricted to `MODERATOR`/`ADMIN`; appeal decisions are ADMIN-only
  via `/api/v1/admin/appeals/**`.
- `reports` — `ContentReport` (`V12__moderation_admin.sql`, V19 adds
  `PUBLIC_DOG_CARD`, V23 adds `COMMUNITY_COMMENT`, V25 adds `PLACE_COMMENT`): reports on published reviews,
  published place comments, publicly readable lost-pet reports, published
  community posts, published comments on published community posts and
  currently public opt-in dog cards from
  `POST /api/v1/reports` (one per reporter/target, no own content,
  `OPEN`/`RESOLVED`/`DISMISSED`). `ReportService` validates targets through
  `ReviewService`/`PlaceCommentService`/`LostPetReportService`/
  `CommunityPostService`/`CommunityCommentService`/`DogService`
  (`ReportTargetInfo`) and writes
  `REPORT_RESOLVED`/`REPORT_DISMISSED` audit entries on admin resolution.
  Closing a report does not alter the publication.
- `admin` — ADMIN-only panel API (`/api/v1/admin/**`) and read projections in
  `AdminReadRepository` (JDBC): overview counters, unified publications list
  with author email/state/rejection/SLA, reports and appeals queues with target
  previews/appellant email, searchable users list, and audit journal with actor
  email/role and target email for user targets. Writes go through
  `AdminUserService` (USER↔MODERATOR, block/unblock with session revocation,
  never ADMIN/self), `AppealService`, `ReportService`, `QuarantineService`,
  `ModerationService` and `PlaceImportService` (P3-2 import of real place
  candidates into the launch city; import rows are attributed to the calling
  ADMIN and enter the existing moderation queue/audit flow). P3-2's admin
  import audit uses only the existing `PLACE_APPROVED`/`PLACE_REJECTED`
  actions — no import action or verification claim was invented. `moderation` owns audit records; `admin` has no duplicate
  audit repository. **P3-3** adds `com.doghood.platform.readiness`
  (`LaunchReadinessService`, `ProductionReadinessGuard` active only in `prod`,
  ADMIN-only `GET /api/v1/admin/launch-readiness`) and `/admin` «Готовность»:
  the guard validates effective resolved properties (launch city, DB password,
  HTTPS S3 endpoint/keys, demo fixtures off, ClamAV+quarantine, rate-limit
  pepper, phone pepper/test mode, real SMTP auth/STARTTLS, sender domain,
  public HTTPS URLs, CORS origins, API docs off, geocoder URL/User-Agent,
  Telegram and Web Push) before the app becomes ready, logging only check ids;
  Telegram/Web Push disabled are warnings. The `prod` profile disables
  Springdoc unless explicitly re-enabled (which the guard then rejects).
  `DOG_CORS_ALLOWED_ORIGINS` configures the allowed origin list. `GET /api/v1/admin/quarantine` projects metadata without
  storage keys/download URLs; `POST /api/v1/admin/quarantine/{id}/purge` delegates
  to `QuarantineService`; `overview` includes `quarantinedFiles`. After P0-4,
  admin projections replace tombstoned user emails with `NULL`, hide deleted
  accounts from user lists/search and blocked counters, and reject role/block
  changes on deleted targets (`409 admin_conflict`).
- `account` — owner-scoped account lifecycle (P0-4). `AccountExportService` /
  `AccountExportRepository` build a JSON export from the caller's own rows and
  presign attachment GET URLs with the configured export TTL (no storage-key
  fields, secrets, other users' data or quarantined files).
  `AccountDeletionService` verifies the current password + `УДАЛИТЬ`, erases
  owned rows via `AccountErasureRepository` (keeping a place card if another
  owner already reviewed it), tombstones `app_users` through `AppUser.tombstone`
  and records `ACCOUNT_DELETED` via `AuditLogService`; private S3 objects are
  deleted after commit through `S3StorageService.deleteQuietly` (transient
  retries, no PII logs).
- `geocoding` — P1-1 maps address search. `GET /api/v1/geo/search?q=&cityId=`
  is public GET in the P0-5 allowlist/public-read bucket. `GeocodingService`
  validates query (3..160 chars, no control chars) and optional existing city;
  `NominatimGeocoder` proxies to configurable `<base-url>/search` with
  `format=jsonv2`, `limit`, `countrycodes=ru`, `accept-language=ru`, city name
  prepended when `cityId` is supplied and a configured identifying `User-Agent`/
  `Accept` header. A global throttle enforces `min-interval` (default 1 req/s,
  waits ≤1.5s, otherwise fail-fast 503); normalized results including `[]` are
  cached in bounded in-memory cache (default 24h); malformed JSON/timeouts/non-200
  return generic `503 geocoding_unavailable`; queries/upstream bodies are never
  logged/echoed. `GeocodingProperties` configures enabled/base URL/User-Agent/
  timeouts/min interval/cache TTL/max results/locale/country codes. No
  autocomplete; `GeocodingController`/DTOs/exceptions only expose
  `{results:[{displayName,lat,lon}]}` or unified errors (`invalid_filter`,
  `geocoding_unavailable`). Frontend `DogMap` (Leaflet 1.9.4, BSD-2-Clause)
  renders configurable OSM raster tiles, attribution + fixthemap link, anchor
  and place circle markers; the `/map` address-search card calls this proxy only
  on explicit submit and selecting a result runs the existing PostGIS nearby
  search. Map data remains separate from the vendor-neutral `places` domain.
- `platform.ratelimit` — P0-5 abuse protection. `RateLimitService` uses
  `V15__rate_limiting.sql` (`rate_limit_buckets`) with an atomic PostgreSQL
  fixed-window upsert; identifiers are stored only as
  `rule:scope:HMAC-SHA256(pepper, value)` (no raw IP/email/user id), attempts
  are counted in `REQUIRES_NEW` transactions so business rollbacks do not erase
  them, and limit breaches throw `RateLimitedException` (429 + `Retry-After`,
  `X-RateLimit-*`). `AuthController` enforces register/login/resend/verify
  rules; content services enforce per-user publication/report/appeal/upload
  rules before validation; `PublicReadRateLimitInterceptor` enforces
  `public-read` on the public GET allowlist per anonymous socket IP or
  authenticated user, plus the dedicated P1-5 `public-dog-search` (30/min) and
  `public-dog-card` (60/min) buckets for opt-in dog card discovery.
  `UserBlockService` enforces `block-user` (30/h default) per blocker;
  `PhoneVerificationService` enforces `phone-code-user` and `phone-code-phone`
  (5/h each) and is disabled unless `test-email-delivery-enabled=true`;
  `TelegramPhoneService.start` enforces `phone-code-user` (5/h) and contact
  verification enforces `phone-code-phone` (5/h);
  `CommunityCommentService` enforces `community-comment-user`
  (30/h); `CommunityReactionService` enforces `community-reaction-user` (120/h);
  `PlaceCommentService` enforces `place-comment-user` (20/h).
  `SecurityConfig` explicitly permits only those public
  GET routes (with private matchers first for `/mine`, `/suggestions`), leaving
  all writes/private routes authenticated. `ClientIpResolver` uses the socket
  peer address; trusted proxy headers are an operational server setting.
  `RateLimitWebConfig` registers the MVC interceptor on `/api/v1/**`.
- `frontend-admin` — `/admin` page (ADMIN-only) with overview and tabs for
  reports/appeals/publications/import/users/quarantine/audit. The P3-2
  «Импорт мест» tab lets an ADMIN enter source name/reference and a JSON array
  of 1..100 real place candidates (documented format, category slugs, real-data
  policy), validates client-side, shows loading/error/retry and a
  created/skipped/suggestion-id summary, and refreshes the overview; imported
  items are moderated through the existing «Публикации» tab or `/moderation`
  (place-suggestion cards show `sourceName`/`sourceReference`); public
  `/places/{id}` shows «Источник импорта» when present. `/profile` (any owner)
  also hosts the data-export card and the account-deletion danger zone with an
  «Аккаунт удалён» success screen. Public `/map`, `/places/{id}`, `/community`,
  `/lost-pets`, `/dogs`, `/dogs/{id}` and `PublicCityChooser` allow guest read-only
  browsing with login CTAs for write actions; `/dogs` lists the city-scoped
  opt-in directory with filters, and `/dogs/{id}` includes `ReportForm` for
  authorized visitors. P2-1 adds inline «Заблокировать автора» on `/community`
  posts and `/blocks` (linked from `/profile`) with unblock and
  loading/error/success/empty/guest states; P2-2 adds the same action to
  lost-pet feed cards, place review cards and `/dogs/{id}` (showing a hidden
  card state) with cross-section labels on `/blocks`. `/profile` also hosts the
  P2-3 «Телефон и доверенный автор» card (trusted badge/source; since P2-7 a
  Telegram start button, «Открыть Telegram-бота» link with pending/expiry hint
  and 1.5 s status polling, or verified phone note; role-trusted
  MODERATOR/ADMIN shows the automatic source by role), trusted-aware forms show instant
  publication copy and buttons on `/community/new`, `/lost-pets/new`,
  `/places/suggest` and `/places/{id}`, and `/admin` users cards show phone/trust
  badges plus «Выдать доверенного»/«Отозвать доверенного» (ADMIN-only
  `PATCH /api/v1/admin/users/{id}/trust`, audited; role-trusted MODERATOR/ADMIN
  shows a disabled «Доверенный по роли» control). Bottom nav «Профиль» opens
  the own public profile `/u/{username}` for onboarded sessions; «Редактировать
  профиль» there opens `/profile` (account/settings + public-profile editor). P2-4 adds expandable
  comments under `/community` post cards (toggle, loading/empty/error/retry,
  post/guest-login states, trusted instant-publication hint, own marker,
  report/block author actions, «Показать ещё комментарии»), a «Мои
  комментарии» section with statuses/rejection appeal/delete, comment cards in
  `/moderation` and the `COMMUNITY_COMMENT` filter in moderation/admin
  publications. P2-5 adds reaction buttons/chips «Поддержать» and «Лапа» with
  counts on `/community` post cards and comment items: guests get read-only
  chips with count-aware labels, authenticated users toggle set/switch/remove
  with disabled pending state, `aria-pressed` active state and inline errors.
  P2-6 adds `PlaceComments` on non-demo `/places/{id}` (newest-first list with
  loading/empty/error/retry and load-more, report/block actions, moderation-
  aware form with trusted hint/notice or moderation notice and guest login
  hint, «Мои комментарии к месту» with statuses/appeals/delete),
  «Комментарии к местам» cards/filter in `/moderation` and `PLACE_COMMENT`
  labels/filter in `/admin` and `/blocks`. `/map` also renders `DogMap`
  (Leaflet, `NEXT_PUBLIC_MAP_TILE_URL`, OSM/ODbL attribution) and explicit
  address-search UI over the geocoder proxy. `/profile` links to `/family`
  (owner invites/roles/removal/revoke + shared-with-me + accept/decline link);
  dog/health/reminders pages render role-specific read-only/write UI, and
  `/login` supports a safe relative `next` return path for invite links.
- `lostpets` — `LostPetReport` (`LOST`/`FOUND`, approximate area, optional coarse
  coordinates rounded to two decimals, optional linked own dog, statuses
  `NEEDS_REVIEW`/`ACTIVE`/`CLOSED`/`REJECTED` plus read-time `EXPIRED`;
  `V8__lost_pet_reports.sql`, extended by `V18__lost_pet_improvements.sql` with
  `extended_at` and `lost_pet_report_photos`). Reports belong to the author's
  profile city and are created hidden; moderation publishes them as `ACTIVE`
  with `publishedAt`/`expiresAt` (default 30 days, configurable 1..365 via
  `doghood.lost-pets.expiry-days`). The author can extend an active non-expired
  report once by `extension-days` (default 30) and close it after found. The feed
  lists only active, non-expired reports of the caller's city. Responses never
  expose the author identity or exact coordinates. Delete of a linked dog sets
  `dog_id` to null while keeping the stored `petName` snapshot.
  `LostPetReportPhotoService` owns optional pending-report photos for reports
  without a linked dog: JPEG/PNG/WebP signature checks, fail-closed antivirus,
  `FileMetadataSanitizer` EXIF/GPS stripping, private S3 objects/signed URLs,
  rollback/after-commit cleanup and quarantine on infection
  (`quarantined_files.lost_pet_report_id`, nullable `dog_id`); photos lock after
  approval and are returned in feed/detail/own list/moderation queue
  (`lostPet.photo`). `AccountErasureRepository` captures and deletes their
  storage keys; export adds `lostPetReportPhotos` and `extendedAt`.
- `community` — chosen MVP social scenario (#3): one city-local text feed
  (`CommunityPost`, `V9__community_posts.sql`). Posts are trimmed 10–2000 chars,
  bound to the author's profile city, created `NEEDS_REVIEW` and pre-moderated
  (`PUBLISHED`/`REJECTED`); the feed returns only published posts of the
  caller's city, newest publication first, excluding authors hidden by P2-1
  blocks in either direction before total/pagination are computed. Authors can
  delete their own posts in any status (missing/foreign posts return the same
  404). P2-9 adds public `author` summaries (username, display name, signed
  avatar URL, trusted badge) to posts and comments and routes `/api/v1/profiles/{username}`
  (profile + published grid) and follow/unfollow; account UUIDs, emails, phone,
  city, role and trust source remain private, and moderation/admin queues stay
  anonymous. P2-4 adds `CommunityComment`
  (`V23__community_comments.sql`): top-level comments on published posts, body
  1..1000 chars, public oldest-first list with block-hidden authors excluded,
  own-comment list/delete, `community-comment-user` rate limit, `NEEDS_REVIEW`
  for regular users and immediate `PUBLISHED` with `auto_published=true` for
  trusted authors; post authors are notified about published comments on their
  posts (community topic, blocked pairs and self skipped). P2-5 adds
  `CommunityReaction` (`V24__community_reactions.sql`): one reaction per user
  per target (`COMMUNITY_POST`/`COMMUNITY_COMMENT`), `SUPPORT` or `PAW`;
  set/switch is an atomic native upsert, remove is idempotent; only published
  posts/comments are reactable, authors hidden by mutual blocks cannot be
  reacted to and their reactions are excluded from viewer counts; guests see
  aggregated counts with `myReaction=null`. Responses embed a `reactions`
  summary `{targetId,targetType,counts,total,myReaction}` on posts and comments.
  P2-8 adds `CommunityPostPhoto` (`V27__community_post_photos.sql`): up to four
  private JPEG/PNG/WebP photos per post (`upload-user` rate limit, fail-closed
  AV scan, lossless EXIF/GPS/comment stripping, sanitized bytes only). Photos
  can be appended only while a post is `NEEDS_REVIEW` or on a `PUBLISHED`
  `autoPublished` post while its author is still trusted (`409
  post_photo_not_allowed` for other moderated/revoked states; `409
  post_photo_limit_reached` after four), and the author can delete a photo in
  any status (`204`, private object removed). Feed, own list and moderation
  queue expose ordered signed URLs only; public responses still contain no
  author id/email/display name. `CommunityPostPhotoService` depends on
  `CommunityPostRepository`, `PublisherTrustService` and the shared
  `S3StorageService`/`AntivirusScanner`/`FileMetadataSanitizer`/`QuarantineService`;
  infected uploads are quarantined under `community_post_id` and post deletion
  publishes `CommunityPostDeletingEvent` so post photos and quarantined objects
  are deleted after commit. P2-9 personal feed (`feed=for-you` for authenticated
  callers) composes published posts of followed authors across cities first
  (`feedSource=FOLLOWING`), then city recommendations from unfollowed authors
  excluding the viewer and hidden authors (`CITY_RECOMMENDED`); `PROMOTED` is
  reserved for future advertising slots (no promoted items are produced).
  P2-10 adds `CommunityCommentPhoto` (`V29__community_comment_photos.sql`): up
  to two private JPEG/PNG/WebP photos per comment (`upload-user` rate limit,
  fail-closed AV, lossless EXIF/GPS/comment stripping, sanitized bytes only).
  Appends are allowed while the comment is `NEEDS_REVIEW` or on a `PUBLISHED`
  `autoPublished` comment while its author is still trusted (`409
  comment_photo_not_allowed` otherwise; `409 comment_photo_limit_reached` after
  two), and the author can delete a photo in any status (`204`, private object
  removed). Moderation queue (`communityComment.photos`), public comment lists
  and own comment list expose ordered signed URLs only; infected uploads are
  quarantined under `community_comment_id`; comment deletion publishes
  `CommunityCommentDeletingEvent` (post deletion fans it out for each comment)
  so photo and quarantine objects are deleted after commit. The legacy city feed
  and explicit `cityId` behavior stay unchanged. Separate groups,
  replies/threading and reactions on other content types are not implemented.
- `blocks` — P2-1/P2-2 user-level blocking (`UserBlock`, `V20__user_blocks.sql`,
  target types extended by `V21__cross_section_blocking.sql`):
  `POST /api/v1/blocks` accepts `{targetType, targetId}` for
  `COMMUNITY_POST`, `COMMUNITY_COMMENT`, `LOST_PET_REPORT`, `PLACE_REVIEW`,
  `PLACE_COMMENT` or `PUBLIC_DOG_CARD` (comments added in V23, place comments in V25), resolves the author via
  content-module `BlockTargetInfo` ports (`CommunityPostService`,
  `CommunityCommentService`, `PlaceCommentService`, `LostPetReportService`, `ReviewService`,
  `DogService`) and stores a unique `(blocker_id, blocked_id)` pair with
  `block-user` rate limiting; `GET /api/v1/blocks` and
  `DELETE /api/v1/blocks/{id}` are owner-only. Responses expose only
  `{id,targetType,createdAt}` (no author/post identity). `BlockVisibilityService`
  is the read port used by `community` (posts and comments) and `lostpets` feed/detail filtering,
  `ReviewService` visible review list/rating, `DogService` direct card hiding,
  and `NotificationService` community/lost-pet notifications (mutual exclusion);
  export lists own blocks without third-party identifiers and account erasure
  removes blocks on both sides.

- Cross-module access goes through ports/services and checks ownership on the
  server: `identity` depends on `notifications.email.EmailOutboxService` (and
  `OwnerProfileService`) to queue verification mail atomically with account
  creation; the email module has no dependency on `identity`. Other boundaries:

- `pets` owns `Dog` and exposes `DogAccessService` (read-only owned-dog checks
  plus minimal `DogReportPreview` facts for explicitly linked lost-pet reports)
  and `DogPhotoGateway` (implemented by `attachments.AttachmentService`, which
  issues a signed report photo only after the report/link authorization).
- `attachments` owns `Attachment` metadata/storage and listens to
  `DogDeletingEvent` to delete stored objects after a dog is removed.
- `health` and `reminders` depend on `DogAccessService`; they do not reach into
  `pets` repositories.
- `places` owns `Place`, `PlaceCategory`, `PlaceAttribute`, `PlaceSuggestion`
  and its search SQL; it reads cities for the demo seeder and the owner profile
  repository for the suggestion's city (same pattern as reminders).
- `reviews` depends on `PlaceService.getReviewTarget` and
  `BlockVisibilityService` (P2-2 review list/total/average filtering) and
  exposes `BlockTargetInfo`; `moderation` depends on
  `PlaceSuggestionService`, `ReviewService`, `LostPetReportService`,
  `CommunityPostService` and `PlaceService.getPlaceNames` and owns the audit
  repository/`AuditLogService`. The moderation queue response contains no
  submitter or author identity. Owning services expose minimal read-only
  `AppealTargetInfo`/`ReportTargetInfo` checks and overturn methods so
  moderation/reports never read foreign publication repositories; `community`,
  `lostpets`, `reviews` and `pets` expose `BlockTargetInfo` to `blocks` for
  P2-1/P2-2 author resolution. `admin`
  depends on the owning services for every write and on `AdminReadRepository`
  for read-only cross-table projections (including `AppUser`/`AuthSession`
  operations via `AdminUserService`). `reports` depends on review/lost-pet/
  community services for target validation and on `AuditLogService`.
  `attachments` depends on `filesecurity` (scanner, sanitizer, quarantine,
  properties); `filesecurity` depends on `attachments.storage.S3StorageService`
  for private objects, on `AuditLogService` for quarantine purge and listens to
  `pets.DogDeletingEvent`, `community.service.CommunityPostDeletingEvent` and
  `community.service.CommunityCommentDeletingEvent` for cleanup. `admin`
  delegates quarantine purge to
  `QuarantineService`. `account` depends on `identity` (`AppUser` tombstone,
  password encoder), `AccountErasureRepository` for owner-scoped SQL,
  `attachments.storage.S3StorageService` for post-commit object deletion and
  `AuditLogService` for `ACCOUNT_DELETED`; it exposes no foreign-module write
  methods and is the only module that tombstones accounts.
- `lostpets` depends on `OwnerProfileRepository` (author's city), `CityRepository`
  (city names), `BlockVisibilityService` (P2-2 mutual feed/detail filtering),
  `DogAccessService` (ownership check and report previews),
  `DogPhotoGateway` (5-minute signed photo for the explicitly linked dog),
  `attachments.storage.S3StorageService`/`StorageProperties` and `filesecurity`
  (`AntivirusScanner`, `FileMetadataSanitizer`, `QuarantineService`) for private
  report photos; it does not read dog or attachment repositories directly.
- `community` depends on `OwnerProfileRepository` (author's city/onboarding),
  `CityRepository` (city names), `BlockVisibilityService` (P2-1 feed and P2-4
  comment filtering), `PublisherTrustService` (trusted auto-publication and
  trusted photo append checks) and, since P2-8, `S3StorageService`,
  `StorageProperties`, `AntivirusScanner`, `FileMetadataSanitizer`,
  `QuarantineService`, `FileSecurityProperties` and `RateLimitService`
  (`upload-user`) for private post photos; `CommunityPostPhotoService` has its
  own `community_post_photos` repository and does not touch attachments/dogs.
  P2-10 adds `CommunityCommentPhotoService` with the same storage/AV/EXIF/
  quarantine dependencies and its own `community_comment_photos` repository;
  `CommunityCommentService` embeds photos in public/mine/queue views and
  publishes `CommunityCommentDeletingEvent`, while `CommunityPostService`
  publishes it for each comment before deleting a post.
  Since P2-9 `CommunityPostService`/`CommunityCommentService` depend on owner
  `AuthorDirectoryService` for public author summaries, follow ids and composed
  feed composition; `PublicProfileController` combines it with
  `CommunityPostService` for profile posts/headers. `blocks.UserBlockService`
  publishes `UserBlockedEvent`, which `AuthorDirectoryService` listens to and
  deletes follows in both directions (no blocks↔owner bean cycle).
  `ApplicationEventPublisher` emits `CommunityPostDeletingEvent` and
  `CommunityCommentDeletingEvent` so photo and quarantine storage objects are
  deleted after commit; it has no direct
  dependency on places, pets or domain attachments. `CommunityCommentService` exposes
  `getBlockTarget`/`getReportTarget`/`getAppealTarget` ports used by `blocks`,
  `reports` and `moderation`. `blocks` depends on
  `CommunityPostService`, `CommunityCommentService`, `LostPetReportService`,
  `ReviewService` and `DogService` `getBlockTarget` ports for author
  resolution, `UserBlockRepository`
  for storage and `RateLimitService` (`block-user`); notifications read
  `BlockVisibilityService` to skip blocked pairs for community post/comment and
  lost-pet notifications. `pets`/`DogService` also reads `BlockVisibilityService` for
  direct card hiding and uses `user_blocks` in `DogRepository` directory SQL.
- `geocoding` depends only on `identity.CityRepository` for city names and on
  the configured external Nominatim-compatible HTTP provider; it writes no DB
  rows and never logs queries. `places` keeps its own PostGIS search and has no
  dependency on the geocoder; `map` UI combines both only through API responses.
- `household` owns household memberships/invitations and depends on `identity`
  (`AppUserRepository`, `TokenService`) and `notifications.email`
  (`EmailOutboxService`); `pets.DogAccessService` reads
  `HouseholdMemberRepository` to resolve `OWNER`/`FAMILY_ADMIN`/`MEMBER`, and
  `health`, `reminders`, `attachments` and `lostpets` go through
  `DogAccessService` rather than touching household tables. `account` erasure
  removes household links for deleted users; no other module writes household
  rows directly.
- `notifications` event facade is called inside the owning business transaction
  by `moderation`/`AppealService` (decisions/appeals), `lostpets` and `community`
  (post publishing and P2-4 comments), `places`/`reviews` (moderation decisions), and the reminder
  scheduler reads `reminders` + `pets`/`household` recipients; `account` erasure
  removes notification rows. Push transport is behind `PushGateway` so tests
  replace it with a recording gateway, while `WebPushGateway` uses an allowlisted
  push-service host allowlist and never logs endpoints/keys/payloads.
- `identity` city rows carry optional `center_lat`/`center_lon`; the Москва test
  city center is a search fallback anchor, not a pilot-city decision. Owners can
  change city later via `PATCH /api/v1/me/city`; existing reminders keep the time
  zone captured at creation.
- The dog's `photo_attachment_id` is optional with `ON DELETE SET NULL`; profile
  photos and health attachments are distinguished by `AttachmentPurpose` so one
  purpose cannot be used in the other flow.

Planned, not yet implemented (in agreed priority order): radius-based lost-pet
alerts (current nearby notifications are city-local because no user coordinates
are stored); **P2** follow notifications, ads
(`PROMOTED` reserved), comment replies/editing, place comment
replies/editing/reactions, reactions on other content types, additional cities;
profiles/follows/personal feed (P2-9), comment photos (P2-10), public author
links on reviews/place comments/lost pets/dog cards (P2-11), follower/following
lists (P2-12) and moderated place photos (P2-13) are implemented; an SMS fallback provider for phone verification
for users without Telegram (P2-7 verifies phones via the free Telegram bot;
legacy email-code test mode is disabled by default) and production Telegram
bot token/public HTTPS webhook operations. `billing` is
later only; a production SMTP
provider/sender domain/DNS, operational ADMIN assignment, automatic SLA
escalation to moderators, post-report takedown of published content, audit
export/retention,
the final legal-retention/grace-period policy for deleted accounts, orphan S3
object reconciliation, production antivirus operations/signature monitoring,
quarantine auto-retention/release policy, human media-moderation queue, PDF
metadata rewriting, production rate-limit thresholds, CAPTCHA/spam scoring,
edge/WAF anti-bot rules, trusted forward-header configuration, public read
caching and the production OSM tile/Nominatim provider choice + Новосибирск
coverage review remain open. The domain model will not depend on a map vendor.
Household sharing uses the same server-side `DogAccessService` checks across
pets/health/reminders/attachments and is covered by owner-scoped tests; future
family refinements (leave/ownership transfer/per-dog sharing/notifications) must
extend these checks instead of adding client-side visibility rules.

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
| Transactional email | Spring Mail SMTP + `email_outbox` dispatcher; Mailpit locally | Provider-agnostic SMTP; registration stays atomic and independent from SMTP availability |
| Moderation/admin | Spring MVC services + append-only audit table + JDBC read model (`AdminReadRepository`) | Unified queue/appeals/reports/blocks; admin projections read-only, every write goes through the owning service |
| File security | ClamAV daemon over TCP INSTREAM (Compose locally) + `FileMetadataSanitizer` + private `quarantined_files` metadata | Pre-storage fail-closed antivirus scan, lossless EXIF/GPS/XMP stripping, metadata-only quarantine; no extra media library |
| Account lifecycle (P0-4) | Owner-scoped JDBC export/erasure repositories + `AppUser` tombstone with anonymized id + post-commit S3 cleanup | Immediate personal-data erasure within the ACID transaction while foreign keys and anonymized moderation/audit history stay valid without PII |
| Abuse protection (P0-5) | PostgreSQL `rate_limit_buckets` fixed windows + HMAC-hashed identifiers (`RateLimitService`) + MVC public-read interceptor | Shared across instances, no raw IP/email/user ids, fail-closed, one consistent `429 rate_limited` contract; no new runtime dependency (no Redis yet) |
| Maps/geocoder (P1-1) | Leaflet 1.9.4 (BSD-2-Clause) + configurable OSM raster tiles; backend `NominatimGeocoder` proxy with 1 req/s throttle, bounded in-memory cache, identifying User-Agent | Interactive map + address search without tying `places` to a vendor, respecting OSM/Nominatim attribution/cache/no-autocomplete policies; provider can be switched via env |
| Family access (P1-2) | `household_members` + hashed single-use email invitations (`V16`) + central `DogAccessService` read/write/owner roles | Owner-managed sharing without per-dog ACL tables; server-side role checks reused by pets/health/reminders/attachments/lost-pets; no client-only visibility rules |
| Notifications (P1-3) | Per-topic `notification_preferences` + VAPID Web Push (`push_subscriptions`/`push_outbox`, JDK crypto RFC 8291/8188/8292) + transactional `email_outbox` + scheduled reminder/push dispatchers (`V17`) | Email and push independently configurable per topic; no third-party push library or vendor lock-in; fail-closed allowlist prevents SSRF; optional VAPID keys keep email working while push is disabled; transactional outbox avoids losing events |
| Lost-pet improvements (P1-4) | `extended_at` + `lost_pet_report_photos` + report-target quarantine (`V18`) + existing `FileMetadataSanitizer`/`AntivirusScanner`/private S3/`QuarantineService` + P0-2 reports/P1-3 city notifications | One-time +30-day extension without re-moderation; photos for found/no-profile dogs reuse the same fail-closed AV/EXIF pipeline and signed URLs as dog photos; infected report uploads are quarantined without inventing dog profiles; complaints/closing/city alerts reuse existing flows; no fabricated nearby radius without user location |
| Public dog cards (P1-5) | V19 indexes + `DogRepository` opt-in city-scoped search + `PUBLIC_DOG_CARD` in `ContentReport`/admin queue + stacked `public-dog-search`/`public-dog-card` rate-limit rules | Owner consent and active/onboarded owner checks enforced in SQL; no nationwide listing or extra search dependency; safe public DTO unchanged; reports reuse P0-2 moderation/admin; scraping limited by hashed fixed windows while keeping ops simple |
| User-level blocking (P2-1/P2-2) | `user_blocks` unique block pair (`V20`, target types extended by `V21`) + `BlockVisibilityService` read port + filtered community/lost-pet/place-review queries + dog directory SQL + `block-user` rule + export/erasure integration | Blocking keyed by content target so anonymous author ids stay private; mutual hiding computed before paging/counting/rating; notifications skip blocked pairs both directions; no display names required; guests unaffected; erasure handles tombstones explicitly |
| Trusted publishers (P2-3) | `app_users` phone/trust columns + `phone_verification_codes` + `auto_published` flags on four publication tables (`V22`) + `PublisherTrustService` checks + admin trust endpoint/audit (+ P2-7 Telegram-bot verification replaces the email test delivery, which is disabled by default) | Explicit trust boolean separate from roles for USER accounts; follow-up: MODERATOR/ADMIN automatically carry effective trust (`TrustSource.ROLE`, derived not persisted), manual trust changes for role-trusted accounts rejected `409 admin_conflict`, demotion removes role-only trust; manual ADMIN grant/revoke overrides verification events; auto-publication skips only moderation (validation/rate limits/blocks still active); places stay `USER_SUBMITTED` (never fake moderator verification); phone codes stored only as HMAC hashes, delivery isolated in test mode by default off; export/erasure covers phone/trust data |
| Community comments (P2-4) | `community_comments` (`V23`, cascade on post delete) + `CommunityCommentService` + unified queue/appeal/report/block target `COMMUNITY_COMMENT` + `community-comment-user` rate limit + `NotificationService` post-author comment notification + export/erasure | Top-level comments on published posts only; regular comments pre-moderated, trusted comments auto-published without a moderator; same rejection vocabulary/appeal flow; authors stay anonymous; block-hidden authors filtered before totals/paging; self/blocked notifications skipped; hard delete by author; place comments remain a separate future flow |
| Community reactions (P2-5) | `community_reactions` (`V24`, polymorphic target type/id, one row per user/target, native upsert + idempotent delete) + `CommunityReactionService` summaries embedded in post/comment DTOs + `community-reaction-user` rate limit + explicit cleanup on post/comment delete and erasure + export list | Two fixed reaction types (`SUPPORT`/`PAW`) without pre-moderation, notifications or extra admin UI; reactions only on published posts/comments; atomic idempotent writes prevent duplicate rows; block-hidden authors excluded from viewer counts and hidden content cannot be reacted to; guests see aggregated counts only; aggregate-only public DTOs preserve author anonymity |
| Place comments (P2-6) | `place_comments` (`V25`, place FK cascade, status/auto-publish checks, place/queue/author indexes) + `PlaceCommentService` (newest-first list, own list/delete, trusted auto-publish, moderation approve/reject/appeal, report/block target ports) + queue `PLACE_COMMENT` view/admin labels + `place-comment-user` rate limit + export/erasure | Comments only on published non-demo places and separate from ratings/reviews; same rejection vocabulary/appeal flow as other publications; authors stay anonymous; block-hidden authors filtered before totals/paging; moderation-topic notifications only to comment author; no replies/editing/photos or reactions; hard delete by author; place cascade on erasure/delete removes comments |
| Telegram phone verification (P2-7) | `telegram_phone_links` (`V26`, SHA-256 token hashes, TTL/status checks) + `TelegramPhoneService` (pending-link binding, sender-only contact validation, E.164 normalization, phone uniqueness, `verifyPhone` auto-trust) + `TelegramWebhookService` (constant-time secret check, `/start` + `contact` parsing) + `TelegramBotClient`/`TelegramBotApiClient` + profile polling UI; email test mode disabled by default | Free alternative to SMS for users with Telegram; Telegram itself verifies phone ownership, bot accepts only the sender's own shared contact; deep-link token stored only as hash and single-use; bot token/webhook secret never logged; replies best-effort so Bot API outages cannot roll back verification; phone still unique across accounts; link rows purged on erasure |
| Community post photos (P2-8) | `community_post_photos` (`V27`, post/owner FK cascade, unique storage key, AV/EXIF flags, ordered post index) + `CommunityPostPhotoService` (4-per-post limit, preflight + post row lock re-check, fail-closed AV, lossless sanitization) + `CommunityPostPhotoController` + signed URLs in post feed/list/moderation DTOs + reuse of download `upload-user`, `QuarantineService` target and `CommunityPostDeletingEvent` cleanup + export/erasure `communityPostPhotos` | Photos share the post's moderation decision and are never public on pending/rejected posts; appends only while pending or by a currently trusted author of an auto-published post so approved/revoked posts cannot gain unreviewed media; originals/filenames/EXIF/GPS never stored or exposed; infected uploads quarantined against `community_post_id`; failures/rollbacks leave no rows or objects; hard delete by author |
| Author profiles, follows and personal feed (P2-9) | `V28` adds unique lowercase handles/display name/bio on `owner_profiles`, `profile_avatars` (private AV/EXIF avatar per user, quarantine target `avatar_user_id`), `author_follows` (unique follower/followee, no self) + `OwnerProfileService`/`ProfileAvatarService`/`AuthorDirectoryService` + `PublicProfileController` + `feed=for-you` section composition with `feedSource` and reserved `PROMOTED` | Instagram-like public identity without exposing account UUID/email/phone/city/role/trust source; existing accounts get a neutral generated handle and can edit it; avatars reuse the same fail-closed AV/EXIF/quarantine pipeline; profile/posts hide deleted/disabled/blocked accounts (404); follows are idempotent, rate-limited and removed when a block is created; personal feed puts followed authors across cities first, then city recommendations excluding followed/own/hidden authors; future ads can be added as another `PROMOTED` feed section without fabricating data now; export/erasure cover profile, avatar, follows and quarantine |
| Community comment photos (P2-10) | `community_comment_photos` (`V29`, comment/owner FK cascade, unique storage key, AV/EXIF flags, ordered comment index) + `CommunityCommentPhotoService` (2-per-comment limit, fail-closed AV, lossless sanitization) + `CommunityCommentPhotoController` + signed URLs in comment public/own/queue DTOs + reuse of `upload-user`, `QuarantineService` target `community_comment_id` and `CommunityCommentDeletingEvent` cleanup + export/erasure `communityCommentPhotos` | Photos share the comment's moderation decision and are never public on pending/rejected comments; appends only while pending or by a currently trusted author of an auto-published comment so moderated/revoked comments cannot gain unreviewed media; originals/filenames/EXIF/GPS never stored or exposed; infected uploads quarantined against `community_comment_id`; failures/rollbacks leave no rows or objects; hard delete by author; post deletion cascades comments' photos/quarantine and their objects |
| Public author links outside community (P2-11) | Reuse `AuthorDirectoryService.summariesForAuthors` in `ReviewService`, `PlaceCommentService`, `LostPetReportService` and `DogService`; add `author` summary to `PlaceReviewResponse`, `PlaceCommentResponse`, `LostPetReportResponse` and `PublicDogResponse`/directory | Same public identity (username/display name/signed avatar/trusted badge) links reviews, place comments, lost-pet reports and opt-in public dog cards to `/u/{username}` without exposing account UUID/email/phone/city/role/trust source; moderation/admin queues stay anonymous; hidden/disabled/deleted profiles yield `author:null` and neutral UI fallback; block filtering and existing privacy rules remain unchanged |
| Follower/following lists (P2-12) | `AuthorFollowRepository` ordered follower/followee queries + `AuthorDirectoryService.listFollowers/listFollowing` + `AuthorListEntryResponse`/`AuthorListPageResponse` + `PublicProfileController` GET `/followers`/`following` (public-read) + `/u/{username}/followers|following` pages (`AuthorRelationsList`) | Public Instagram-like lists with only visible public accounts (deleted/disabled/blocked filtered before total/paging), newest-follow order, `following`/`self` viewer flags, paging 1..50/offset 0..10000, 404 hidden target profile, guest browse + inline follow/unfollow for authenticated users; no new schema/migration; counters remain raw follow totals |
| Moderated place photos (P2-13) | `V30` adds `place_photos` (place/author FKs, private key, AV/EXIF/moderation state checks, indexes) + `quarantined_files.place_id` + moderation target/appeal/action checks; `placephotos` module (`PlacePhotoService`, controller, repo, DTOs) + moderation queue/decisions `PLACE_PHOTO` + appeal/overturn + export `placePhotos` + erasure/place cascade cleanup + `PlacePhotos` UI and moderation/admin labels | Photos attach only to published non-demo places, max 6 active (pending+published), all pre-moderated (decision #15) with fail-closed AV, lossless EXIF/GPS stripping, private signed URLs; reject reason + single appeal + admin overturn; infected uploads quarantined against `place_id`; delete/cascade removes objects; no reports/blocks/author links on photos, no suggestion-flow photos and no row lock on the 6-photo limit in this slice |
| CI | GitHub Actions | Lint/test/build on every PR |
| City reference data | `hflabs/city` (Wikipedia city list), CC BY-SA 4.0 | Full Russian city directory with coordinates; attribution recorded in README/migration |

## Privacy and security defaults

- Tokens and private documents are never logged; storage keys and original
  filenames are not exposed in API responses. Email confirmation tokens are
  32 random bytes (base64url), stored only as SHA-256 hashes, single-use and
  expiring after 24 h by default; verification links appear only in the email
  body, which is cleared from the outbox after successful delivery. Resend
  always returns the same generic `202` (valid email format) with a 60 s
  cooldown so emails cannot be enumerated; registration returns no session
  before confirmation and unverified accounts cannot authenticate.
  Registration never fails because SMTP is unavailable (transactional outbox,
  max 5 attempts); `/actuator/health` excludes the mail indicator by default so
  SMTP outages are not liveness failures. Recipient addresses, tokens and mail
  bodies are never written to logs.
- Trusted publishers/phone verification (P2-3, P2-7): the legacy 6-digit
  email-code test mode stores only HMAC-SHA256(pepper, userId+phone+code),
  expires after 10 minutes, allows max 5 attempts and one active code per user,
  and is disabled by default (`503 phone_test_mode_disabled`; enable only for
  local/tests). Primary phone verification (P2-7) is the free Telegram bot:
  one-time 32-byte base64url deep-link tokens are stored only as SHA-256 hashes
  in `telegram_phone_links` (TTL 10 min, one pending link per user, no phone
  numbers/Telegram names in that table); `/start <token>` binds numeric Telegram
  user/chat ids and only a `request_contact` contact whose `user_id` equals the
  sender is accepted; the phone is normalized, `phone-code-phone` limited,
  checked for uniqueness and stored with `AppUser.verifyPhone` (auto-granting
  `PHONE_EMAIL` trust when email is verified). The webhook requires the
  Telegram secret header (constant-time compare) and returns `503` when the bot
  is not configured; bot token and webhook secret are never logged, Telegram
  API replies are best-effort and link rows are deleted on account erasure.
  Verified E.164 phone numbers are
  unique across accounts (`409 phone_already_used`) and are never public (own
  profile/export and masked presence in admin only). `trusted_publisher` is separate
  from roles; manual grant/revoke is ADMIN-only and audited; revoke clears trust
  fields but keeps email/phone verification. Trusted auto-publication skips
  moderation queue/rejection/appeal and moderation-approved notifications only:
  length/format validation, rate limits, block visibility and reporting still
  apply; `auto_published=true` and `moderated_by/at=NULL` distinguish it in the
  database, trusted place suggestions stay `USER_SUBMITTED` (never
  `MODERATOR_VERIFIED`), and trusted active auto-published lost-pet reports may
  still manage report photos through the AV/EXIF pipeline. Account erasure
  removes phone codes and tombstones phone/trust fields.
- Community comments (P2-4): comment bodies are trimmed 1..1000 chars; public
  responses never include author ids/emails; only published comments of a
  published post are publicly readable (pending/rejected hidden; hidden or
  missing post returns `404 post_not_found`), and only the author can hard-delete
  a comment (`404 comment_not_found` for foreign/missing). Rate limits
  (`community-comment-user` 30/h), block visibility, reports and input
  validation remain active for trusted authors; trusted comments are
  `PUBLISHED` with `auto_published=true` and `moderated_by/at=NULL`, regular
  comments go through the shared moderation queue (`COMMUNITY_COMMENT`),
  rejection vocabulary/appeal flow and audit actions. Notifications about a
  published comment go only to the post author via the opt-in community topic
  (never to the commenter about themselves, never across a block in either
  direction, and never with author identity). Export includes own
  `communityComments` and `communityCommentPhotos` (P2-10); erasure deletes the
  account's comments, comment photos and comment quarantine rows/objects, and
  blocks on both sides (comments on a deleted post cascade with it, and post
  erasure also cleans commenter photos/quarantine rows on that post).
- Community reactions (P2-5): reactions are aggregate-only in responses (no
  user ids/emails); `myReaction` is returned only for the authenticated caller.
  Writes require a published target not hidden by mutual blocks and are limited
  by `community-reaction-user` (120/h default); repeat set is a no-op and remove
  is idempotent. Counts exclude authors blocked by the viewer in either
  direction for authenticated viewers (guests see all). No pre-moderation,
  audit action or notification is generated for reactions. Deleting a comment
  or post removes reactions on it (post deletion also removes reactions on its
  comments); export lists the caller's own reactions; account erasure removes
  the user's reactions and all reactions targeting the user's posts/comments
  (including comments on the user's posts).
- Place comments (P2-6): bodies are trimmed 1..1000 chars; public responses
  never include author ids/emails; only published comments of a publicly visible
  place are publicly readable (newest first; hidden/missing place `404
  place_not_found`), demo places reject creation (`400 comment_not_allowed`),
  and only the author can hard-delete (`404 comment_not_found` for foreign/
  missing). Rate limits (`place-comment-user` 20/h), block visibility and
  reports stay active for trusted authors; trusted comments are `PUBLISHED`
  with `auto_published=true`/`moderated_by/at=NULL`; regular comments join the
  queue (`PLACE_COMMENT`), rejection vocabulary, appeal flow and audit
  actions, with moderation-topic notifications only to the comment author.
  Comments never alter ratings/reviews. Export includes own `placeComments`;
  erasure deletes own place comments, and deleting a place cascades its
  comments.
- Author profiles/follows (P2-9): public fields are `username`, optional
  `displayName`/`bio`, signed avatar URL and the public `trustedPublisher`
  badge; account UUIDs, email, phone, city, role, trust source, follow lists
  and push settings are never public. Usernames are 3–30 lowercase
  `[a-z0-9._]`, start/end alphanumeric with no `..`, unique (`409
  username_taken`), and existing accounts receive a neutral generated
  `user_<12 hex>` handle. Bio/display name are trimmed plain text (no control
  chars except newline/tab in bio) and validated to 300/80 chars. Profile
  updates (`profile-update-user` 20/h) and follows (`follow-user` 60/h) are
  rate-limited per user. Blocking is mutual: a blocked/blocker, deleted,
  disabled or missing profile and its posts all answer `404 profile_not_found`;
  blocking deletes follows in both directions (unblock does not restore them).
  Guests can view public profiles/published grids and get a login CTA instead
  of follow controls. Public profiles expose only `PUBLISHED` community posts;
  pending/rejected posts stay in the author's own list. Avatars are ≤10 MB
  JPEG/PNG/WebP, AV fail-closed, EXIF/GPS/comment-stripped, stored privately
  under random keys and quarantined by `avatar_user_id` on infection; only
  signed URLs leave the server. Account erasure removes profile, avatar,
  follows, quarantine rows/objects, and `GET /api/v1/me/export` adds public
  profile fields, avatar signed link without storage key, and the caller's own
  following usernames.
- Public author links outside community (P2-11): published place reviews and
  place comments, publicly readable lost-pet reports and opt-in public dog cards
  include the same public `author` summary (`username`, optional `displayName`,
  signed avatar URL, `trustedPublisher`) and never account UUIDs, email, phone,
  city, role, trust source or storage keys. Lists batch-load summaries via the
  shared `AuthorDirectoryService`; summaries are omitted (`null`) for
  deleted/disabled/hidden profiles so the UI uses the neutral «Пользователь
  Doghood» fallback. Moderation and admin queues remain anonymous. Existing
  block visibility rules still hide blocked authors' content mutually for
  authenticated viewers; guests see public content and author links.
- Public follower/following lists (P2-12): `GET /api/v1/profiles/{username}/followers|following`
  are public GETs (optional viewer token, `public-read` rate limit) returning
  `{items:[{author, following, self}], total, limit, offset}` newest-follow
  first. Only public accounts are listed: deleted/disabled profiles and authors
  hidden from the authenticated viewer by mutual blocks are excluded before
  total/paging (guests see all public accounts); hidden/missing target profile
  returns `404 profile_not_found`; invalid paging returns `400 invalid_filter`
  (`limit` 1..50 default 20, `offset` 0..10000). Each author is the same public
  summary (no account id/email/storage key); `following` indicates whether the
  viewer follows the row author and `self` marks the viewer's own row. No new
  table/migration is required; follow rows are still removed on account erasure
  and block creation.
- Moderated place photos (P2-13): only authenticated users can upload
  JPEG/PNG/WebP ≤10 MB to published non-demo places; every photo starts
  `NEEDS_REVIEW` (trusted authors do not bypass moderation for place photos),
  max 6 active (pending+published) per place, `upload-user` rate-limited; files
  use the same fail-closed ClamAV, lossless EXIF/GPS/comment stripping and
  private random-key storage. Public list exposes only `PUBLISHED` photos of
  publicly visible places with signed URLs/metadata, never storage keys,
  original filenames or author account ids/emails; own list shows the author's
  photos in any status with rejection reason/comment. Photos are anonymous
  media attached to the place card (no author summary, reports, blocks or
  reactions in this slice). Rejections allow one appeal within 14 days and an
  ADMIN overturn publishes the photo. Infected uploads create no `place_photos`
  row and are quarantined under `quarantined_files.place_id`; admin quarantine
  exposes `placeId` without key/path/filename. Author deletion removes the row
  and object after commit; account erasure removes own photos/quarantine and
  cascades suggested places with no reviews (and all their photos/quarantine
  rows/objects); export adds `placePhotos` with temporary signed links.
- Community post photos (P2-8): only JPEG/PNG/WebP up to 10 MB are accepted
  (signature detection, not client MIME/filename); files are scanned before
  storage (AV outage `503 file_scan_unavailable`, infected `422 file_infected`
  and quarantined), sanitized losslessly (EXIF/GPS/XMP/comments/trailing data
  removed; invalid structures rejected `400 invalid_file`) and stored privately
  under random keys. Responses expose only signed URLs (`downloadUrl`,
  `downloadUrlExpiresAt`, 5-minute default) and metadata, never storage keys,
  owner ids on photo objects, emails or original filenames. Maximum four photos
  per post is enforced under the post row lock; appends require the author's
  own post in `NEEDS_REVIEW`, or an auto-published `PUBLISHED` post while the
  author is still trusted (`409 post_photo_not_allowed` / `409
  post_photo_limit_reached`). Moderation previews (`communityPost.photos`) are
  queued only for pending posts; public feed photos exist only when the post is
  published; own list shows own photos in any status. Photo deletion is
  author-only in any status, removes the row and schedules private object
  deletion after commit; missing/foreign post `404 post_not_found`, missing
  photo `404 photo_not_found`. Post deletion and account erasure remove photo
  rows and storage objects; export lists `communityPostPhotos` with temporary
  signed links and `metadataStripped`/`antivirusCheckedAt` fields. Quarantined
  post uploads store `community_post_id` (and no dog/report target) and are
  removed with the post or account.
- Community comment photos (P2-10): up to two JPEG/PNG/WebP images ≤10 MB per
  comment reuse the same signature detection, fail-closed AV, lossless metadata
  sanitization and private random-key storage; responses expose only signed URLs
  and metadata (no keys/owner ids/emails/filenames). Appends are allowed only
  while the comment is `NEEDS_REVIEW` or on a `PUBLISHED` `autoPublished`
  comment while its author is still a trusted publisher (`409
  comment_photo_not_allowed` / `409 comment_photo_limit_reached`); the author
  can delete a photo in any status. Public lists expose photos only for
  published comments on published posts; own list includes all statuses for the
  author; moderation queue previews pending comment photos anonymously. Infected
  uploads are quarantined under `quarantined_files.community_comment_id` and are
  removed with the comment/account; post deletion cascades comment photo and
  quarantine rows and deletes their objects after commit. Export lists
  `communityCommentPhotos` with temporary signed links and
  `metadataStripped`/`antivirusCheckedAt`; erasure also collects objects for
  commenters on the erased author's posts.
- Uploaded files are checked by magic bytes, not client MIME type or filename.
  Profile photos are images only; health attachments may also be PDF. Limits are
  10 MB per file. Before storage every file is scanned by antivirus (fail-closed;
  `disabled` mode only for tests/diagnostics) and JPEG/PNG/WebP metadata is
  stripped losslessly (EXIF/GPS/XMP/comments/unknown chunks/trailing bytes);
  structurally invalid media is rejected (`400 invalid_file`). Infected uploads
  return `422 file_infected`, never enter `attachments`/normal keys and have no
  signed URL; when quarantine is enabled they are isolated under a private
  `quarantine/` prefix with metadata-only ADMIN access and audited purge
  (`QUARANTINE_PURGED`). PDFs are scanned and private but not rewritten. Original
  filenames and client MIME types are never stored or returned; file bytes and
  scan signatures are never logged. Scanned-storage status and strip flag are
  recorded on each attachment; S3 bucket/put retries transient transport errors.
  P1-4 report photos use the same pipeline and store metadata/objects in
  `lost_pet_report_photos`; infected report uploads are quarantined via
  `quarantined_files.lost_pet_report_id` (dog_id nullable, target-present check)
  and shown to admins by report id only. P2-8 community post photos reuse the
  same pipeline and store metadata/objects in `community_post_photos`; infected
  post uploads use `quarantined_files.community_post_id` (three-way
  target-present check) and are shown to admins by post id only.
- Objects are private; read access is granted only after server-side ownership
  and visibility checks, using signed URLs with a 5-minute TTL.
- Public dog cards are opt-in; any visitor (including anonymous guests) can read
  the card by link and discover opt-in cards through the city-scoped `/dogs`
  directory (P1-5). The response contains name, photo, breed, sex, age in months
  and the P2-11 public `author` summary (username/display name/signed
  avatar/trusted badge, or `null` when the owner's public profile is hidden);
  owner account id/email, notes, exact birth date and storage keys are never
  exposed. Missing, hidden and blocked/deleted-owner cards all return
  `404 dog_not_found`; private dog CRUD/health endpoints stay 401. Guests must
  pass `cityId` (authenticated callers fall back to profile city), `q` matches
  only name/breed with escaped ILIKE (≤80 chars), sex is a fixed enum and
  `limit`/`offset` are capped; no nationwide listing exists. Opt-out is
  immediate. Card reports use `PUBLIC_DOG_CARD` in the shared P0-2 report queue
  with author/reporter emails only for ADMIN; cards are not auto-unpublished.
- Health records are private to the owner and are not diagnoses or dosages.
- P0-5 public read: only GET routes for cities, place categories/search/detail,
  published reviews, active lost-pet feed/detail, published community feed and
  opt-in dog cards (directory P1-5 + direct card) are anonymous (`SecurityConfig`
  allowlist + public-read rate limit per anonymous socket IP or authenticated
  user, plus dedicated P1-5 `public-dog-search`/`public-dog-card` buckets).
  Directory and community/lost-pet city feeds require `?cityId=` for guests
  (`400 city_required`; malformed or unknown -> `400 invalid_filter`);
  authenticated callers keep the profile-city fallback. Pending/rejected/hidden
  content and private lists stay 404/401 and public responses carry no author
  ids/emails or storage keys. Exact browser
  geolocation is requested only on explicit click, sent only as search
  coordinates and never stored or logged. Places are visible only in public
  statuses; `NEEDS_REVIEW` and `REJECTED` (and disabled demo rows) return the
  same `404 place_not_found`.
- Maps/geocoder (P1-1): `/api/v1/geo/search` is an explicit-submit public GET
  in the public-read rate limit bucket; there is no autocomplete and no
  geocoder call on page load. Queries (addresses) are not logged or stored in
  the DB; normalized results are kept only in a bounded in-memory per-instance
  cache (24h default) and upstream requests are throttled to ~1/s with a
  configured identifying User-Agent. Timeouts/errors return generic 503 without
  upstream bodies. OSM raster tiles load directly from configurable
  `NEXT_PUBLIC_MAP_TILE_URL` with visible OSM/ODbL attribution and a
  "report a map issue" link; no bulk/prefetch/offline features, no restrictive
  Referrer-Policy. Leaflet text is inserted via DOM `textContent`/React text to
  avoid HTML injection from place/geocoder names. Public Nominatim/tile servers
  have no SLA; pre-launch coverage/provider review remains open.
- Rate limiting/anti-spam (P0-5): DB-backed fixed windows with HMAC-hashed
  identifiers (pepper configured via `DOG_RATE_LIMIT_PEPPER`, never raw
  IP/email/user id in `rate_limit_buckets` or logs); attempts counted in a
  separate `REQUIRES_NEW` transaction; auth (register/login/resend/verify),
  per-user content/report/appeal/upload and public-read rules; violations return
  `429 rate_limited` with `Retry-After`/`X-RateLimit-*`. Public read is only a
  baseline per-IP/user limit — CAPTCHA/spam scoring, edge WAF/CDN anti-bot and
  trusted forwarded-header configuration remain open. Existing pre-moderation,
  validation and unique constraints remain the anti-spam baseline.
- Account lifecycle (P0-4): `GET /api/v1/me/export` is available only to the
  authenticated owner (no valid session for a deleted account), returns
  `Cache-Control: no-store` and `Content-Disposition: attachment` and includes
  only own rows plus temporary signed attachment URLs (no password hashes,
  sessions, tokens, other users' data, storage-key fields or quarantined
  uploads). `POST /api/v1/me/delete` requires the current password and the
  exact confirmation phrase `УДАЛИТЬ`; owned rows are erased in one transaction
  with the tombstone, sessions are revoked, the original email is freed for a
  fresh account, and S3 attachment/quarantine objects are deleted after commit
  with retries (failures logged without keys/PII). The tombstone uses
  `deleted+<uuid>@deleted.invalid` and a random unguessable hash; admin
  projections hide tombstoned emails and exclude tombstones from lists,
  blocked counters and mutations. Erasure also removes household memberships
  where the user is owner or member and invitations owned by/addressed to the
  user; shared dog files/health rows owned by another household owner remain. Audit entries retain only ids/codes/timestamps;
  the 30-day grace/legal-retention policy remains open.
- Family access (P1-2): roles are always enforced server-side by
  `DogAccessService` (read = owner or household member; write =
  `OWNER`/`FAMILY_ADMIN`; owner-only visibility/delete/household management);
  foreign dogs are indistinguishable `404 dog_not_found`, known shared dog
  without permission is `403 forbidden`. Invitations are single-use, SHA-256
  token hashed, expire after 7 days default, delivered only by email through the
  outbox, scoped to the invited verified email (mismatch 403); only the owner of
  the household can invite/revoke/change roles/remove; raw tokens never appear
  in API/DB/logs. Owners see member emails and members see the owner email of
  households they joined (intentional household identity); no public endpoint
  exposes household membership. Invites are rate-limited (10/h per owner).
  Health attachments/photos remain private to the household (all roles read,
  `OWNER`/`FAMILY_ADMIN` write); uploaded files belong to the dog owner so
  member account deletion cannot break shared dog data. Shared-dog export for
  members and member leave/ownership transfer remain open.
- Notifications (P1-3): preferences and push endpoints are private to the
  authenticated user; push endpoint URLs, `p256dh`/`auth` subscription secrets,
  VAPID private key and payload text are never logged or returned (only the
  public VAPID key is exposed in settings). Push endpoints must use HTTPS on an
  allowlisted browser push-service host (no userinfo/fragment/non-443 port;
  loopback HTTP only allowed internally for gateway tests), blocking SSRF.
  VAPID key pairs are validated at startup without echoing values. Messages never
  include private notes, passwords, tokens or moderator-only data; email bodies
  are cleared after delivery as before. New writes use the authenticated
  `notification-settings-user` limiter (60/hour default). Per-topic defaults:
  reminders/lost pets/moderation on, community off; transactional emails always
  send. Export includes only preference booleans, not push capability URLs/keys;
  erasure removes preference/subscription/outbox rows. Live checks verify the
  push outbox/API, not real Google/Mozilla/Apple push delivery; unit tests verify
  RFC 8291/8188 encryption + VAPID JWT against a local HTTP server.
- `/api/v1/moderation/**` requires `MODERATOR` or `ADMIN`; `/api/v1/admin/**`
  requires `ADMIN` (checked on the server per request; roles are not
  self-assignable, `ADMIN` is SQL-only). Queue responses omit author/submitter
  identity and emails; admin projections intentionally show author/reporter/
  actor emails for user management and reports. Rejection requires a reason
  code and optional comment (visible only to the author and admins); appeals are
  author-only, one per publication, window-limited (14 days default) and
  decided by `ADMIN`; report submission is authenticated, one per reporter per
  publication, cannot target own or hidden content (including hidden/private dog
  cards), and its response exposes no identities. Admin report previews for
  `PUBLIC_DOG_CARD` show the dog name/breed and owner email without notes.
  Blocks require a reason, revoke sessions immediately and make the
  account unauthenticatable (`403 account_blocked`). Audit journal rows store
  actor/target ids, action codes, structured details (reason codes/role
  transitions/appeal ids) and timestamps; free-text notes, request bodies,
  tokens and passwords never enter the journal or application logs.
- Demo places cannot be approved/verified or reviewed. User suggestions are
  created hidden and only become searchable after a moderator approves them as
  `MODERATOR_VERIFIED` with a real verification timestamp; that approval
  semantics is a technical default (open question #4), not a settled
  verification policy.
- Lost-pet reports never store exact coordinates: optional approximate
  coordinates are rounded to two decimals in the browser (if geolocation is
  used, only after an explicit click) and again on the server; a database check
  rejects finer precision. The feed is limited to the caller's profile city and
  expired/closed/pending reports never appear in the active feed. Author
  identity and emails are not exposed in responses or the moderation queue.
  Linking an owned dog in a report shows only its name, breed, sex and signed
  photo URL (5-minute TTL) and does not enable the dog's public card; notes,
  birth date, health records and owner contacts stay private. Lost-pet reports
  are created hidden and require moderator approval unless the author is a
  trusted publisher (P2-3: auto-published `ACTIVE` with `autoPublished=true`);
  P1-3 notifies active
  verified city residents (excluding the author) about newly published reports
  according to their `LOST_PETS` preferences. P1-4 adds one-time +30-day
  extension and optional report photos while pending (trusted auto-published
  active reports may still manage photos) and only for reports
  without a linked dog: files pass signature/size checks, fail-closed AV scan,
  EXIF/GPS stripping, private storage and signed URLs; pending photos are never
  public, infected uploads are quarantined by report target (no dog id invented),
  and photos lock after publication. Complaints use P0-2 target
  `LOST_PET_REPORT`; closing after found is author-only. Radius-based alerts and
  post-publication photo editing remain open (open questions #12/#17).
- The community feed is city-local; guests read a chosen city, while signed-in
  users can open the personal `feed=for-you` (followed authors across cities
  first, then city recommendations excluding followed/own/blocked authors, with
  `PROMOTED` reserved for future ads). Posts are pre-moderated
  before appearing in the city feed unless the author is a trusted publisher
  (P2-3 auto-published `PUBLISHED` with `autoPublished=true`); pending and
  rejected posts are visible only
  to their author's own list. P2-4 comments are public to read for published
  posts of the city feed (guest-visible unless block-filtered for a signed-in
  viewer), while creating comments requires login and a completed city profile;
  regular comments are pre-moderated and trusted comments publish immediately.
  Since P2-9, community posts/comments expose a public `author` summary
  (username/display name/avatar/trusted badge) and link to `/u/{username}`;
  moderation/admin queues stay anonymous and there are no replies/threading yet.
  P2-10 comment photos (up to two per comment) are rendered from short-lived
  signed URLs with the same pending/trusted append and moderation rules as post
  photos; pending/rejected comments never expose photos publicly, and comment
  deletion/post cascade/erasure remove rows and private objects.
  P2-5 reactions (`SUPPORT`/`PAW`) are available on published posts and comments
  for authenticated users (guests see read-only counts), with block-aware
  aggregated counts and no moderation/notifications. P2-6 place comments live
  on published non-demo place cards (newest first, pre-moderated with trusted
  bypass, separate from reviews/ratings; demo places are not commentable).
  P2-7 phone verification runs through the Telegram bot deep link and contact
  sharing; the legacy email-code test mode is disabled by default. P2-8 post
  photos are rendered from short-lived signed URLs in the city feed, own list
  and moderation queue; pending/rejected posts never expose photos publicly,
  regular authors cannot append photos after moderation and trusted
  auto-published photos are only appendable while trust remains. P2-9 public
  profiles expose only published posts/counters and a signed avatar; hidden,
  deleted, disabled or blocked profiles are indistinguishable `404
  profile_not_found`, while follow/unfollow requires login and public
  follower/following lists (P2-12) expose only visible public accounts with
  guest browse and inline follow controls for authenticated viewers. Post
  responses still expose no account id, email,
  phone or city; the moderation queue uses the neutral label “Пользователь
  Doghood”. Posts are plain text plus up to four photos, and comments are plain
  text plus up to two photos (no HTML); only the
  author can delete a post/comment or its photos (foreign and missing targets are
  indistinguishable). Reporting published posts is available (P0-2). P2-1/P2-2
  add user-level blocking across community posts, lost-pet reports, place
  reviews and public dog cards: blocks are mutual for feed/detail/review/
  directory visibility and community/lost-pet notifications, review totals and
  averages are recomputed over visible reviews, responses/lists/exports never
  reveal blocked user ids/emails or source ids, no notification is sent to the
  blocked user, and account erasure removes blocks on both sides. Guests,
  unrelated users, own lists and moderation/admin queues are unaffected. Admin
  block visibility/reasons, follow notifications, reactions on other content
  types and media moderation remain open (#4, #14, #18). P2-11 adds public
  author links on published place reviews/comments, lost-pet reports and opt-in
  public dog cards (neutral fallback for hidden/disabled/deleted profiles,
  anonymous moderation queues); P2-12 adds public follower/following lists with
  visible-account filtering, viewer flags and inline follow/unfollow; P2-13 adds
  moderated place photos with appeals, place-target quarantine and erasure
  cascade cleanup.
- No map tiles or geocoding provider is embedded. The external route action on
  place details stays disabled unless `NEXT_PUBLIC_ROUTE_URL_TEMPLATE` is set
  with `{lat}`/`{lon}` placeholders; the provider choice is an open question.
- Antivirus scanning and image metadata stripping are implemented in P0-3;
  a human media-moderation queue, PDF metadata rewriting, quarantine
  auto-retention/release, automatic SLA escalation notifications, production AV
  operations/signature monitoring and production VAPID/SMTP operations are not
  implemented yet and remain open questions.

## Non-goals for MVP

GPS tracking and route history, telemedicine/diagnoses, payments and marketplace,
fake places/reviews, full messenger, AI recommendations.

## Verification rule

Nothing is called "working" unless the actual command was run and its result is
reported in the task summary.
