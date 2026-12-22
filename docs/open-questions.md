# Open questions

Product decisions still required from the team. Do not silently invent answers.

| # | Question | Blocks | Current implementation status |
| --- | --- | --- | --- |
| 1 | First pilot city / district | Places seed, locale, nearby tests | Updated by product decision (Dec 2026): the four **test cities** are Москва, Санкт-Петербург, Новосибирск and Красноярск, and the profile picker searches all 1116 cities of Russia from the `hflabs/city` reference list. Test cities are real cities (not `demo=true`). A suggestion is bound to the owner's profile city and becomes public after approval. **Still open:** the final pilot city/district for launch, manual verification of a real place base, and whether the launch stays city-limited. |
| 2 | Map/geocoding provider (coverage, license, price, attribution) | Map adapters, tile/attribution UI | Still open. Slice 5/6 ship list-based PostGIS nearby search without map tiles, geocoding or a vendor tie-in; city center coordinates come from the city directory and are only a fallback search anchor. The external route action is disabled unless `NEXT_PUBLIC_ROUTE_URL_TEMPLATE` is configured with `{lat}`/`{lon}`; no provider is chosen in code. |
| 3 | Single MVP social flow: walks/meetups **or** local groups/feed | Community module schema/API | **Decided (Dec 2026): local groups/feed.** Slice 8 MVP is one city-local text feed with pre-moderation, author deletion and moderation queue integration (`V9__community_posts.sql`, `/community`, `/community/new`). Separate groups/join flows, comments, reactions, media, private messages and author display names remain future work (#18); walks/meetups are not part of this MVP. |
| 4 | Moderation rules: actual verification checklist, SLA, appeal, rate limits, audit retention, who becomes a moderator/admin | Moderation queue and roles | Slices 6–8 technical baseline: unified queue over pending place suggestions, reviews, lost-pet reports and community posts, approve/reject decisions, `moderation_actions` audit rows (ids/action codes only), roles `USER`/`MODERATOR`/`ADMIN` stored in `app_users.role` and checked server-side; roles are assigned operationally via DB (no API/UI). Approval of a suggestion currently publishes it as `MODERATOR_VERIFIED` with `lastVerifiedAt=now` — a technical default. **Still open:** what a moderator must actually verify before approving places, lost-pet reports or community posts, SLA, appeals, rate limits, audit retention/export, role assignment process and admin panel. |
| 5 | Auth method and contact verification (email/phone/OAuth) | Production auth | Slice 2 technical assumption only: email + password (BCrypt) with an opaque 12-hour bearer token. No phone, OAuth or contact verification. |
| 6 | UI locales for pilot (RU only or RU + local language) | Copy/i18n | Slice 2 ships `ru` only; other locales are rejected by the API. |
| 7 | Demo fixtures policy and labelling in pilot builds | Test data/UX | The city directory is real reference data (four featured test cities + all cities of Russia from `hflabs/city`, CC BY-SA 4.0; no `demo=true` cities). Five synthetic demo places remain in the Москва test city, gated by `DOG_PLACES_DEMO_FIXTURES` (default `true` locally; set `false` outside local development), labelled “Демо-место · не проверено”, never verified, not reviewable, hidden when the flag is off. Playwright uses explicit API mocks. **Still open:** final policy for any demo fixtures in pilot/production builds (including whether they may live in a real city). |
| 8 | Retention and account deletion/export policy | Privacy implementation | Not implemented at account level. Slice 4 deletes a dog's stored photo/attachment objects when the photo, health entry or dog is deleted; full account deletion/export is still open. |
| 9 | S3-compatible storage provider for pilot/staging (local dev uses unmaintained `bitnamilegacy/minio` because official MinIO images are not publicly pullable here) | Attachment storage in deployment | Slice 4 uses the S3-compatible AWS SDK v2 against MinIO locally (`DOG_STORAGE_*` overrides). No production provider chosen. |
| 10 | Household access rules: invite model, roles, permission scopes, revocation and audit | Sharing dog profiles and health records | Slice 3/4 are owner-only. No household invitations are implemented yet. |
| 11 | Dog photo and private document policy: upload limits, MIME checks, antivirus, moderation, EXIF stripping, retention | Pet profile media and health attachments | Slice 4 implements the technical baseline: JPEG/PNG/WebP ≤10 MB for profile photos (PDF rejected for photos), JPEG/PNG/WebP/PDF ≤10 MB for health attachments, server-side signature detection, private objects, 5-minute signed URLs, owner-only access and cleanup on replace/delete. **Still open:** antivirus/scanning, moderation of photos, EXIF/location stripping, retention windows and legal policy. |
| 12 | Notification delivery channels (email/push) and preference controls | Reminder delivery; lost-pet and community notifications | Slice 4 stores reminders, shows them on the home screen and records completion history only. Slice 7 lost-pet reports and slice 8 community feed are in-app only; no email/push notifications about new reports, posts or decisions are sent. No email/push delivery or preference UI yet; deferred to slice 9. |
| 13 | Public dog card discovery and abuse controls | How other users find public cards; search/rate limits/reporting | Slice 4 provides an opt-in public card at `GET /api/v1/public/dogs/{id}` (frontend `/dogs/{id}`) exposing only name, photo, breed, sex and age in months. There is no public directory, search, reporting or rate limiting yet; those depend on later slices. |
| 14 | Anonymous access and rate limiting for places/reviews/moderation/lost-pet/community endpoints | Public SEO/website visitors, abuse protection | Slices 5–8 require a bearer token for categories, search, detail, suggestions, reviews, lost-pet reports, community posts and moderation. Anonymous public read access and per-user/IP rate limiting are not implemented; logged-in-only access and no rate limit are technical defaults, not final decisions. |
| 15 | Place photos and comments/replies | Place media, review threads | Product direction (Dec 2026): users may later add photos/comments to places and reviews. Not implemented: slice 6 supports text + rating reviews only (one per user per place, moderated). Media moderation/antivirus, comment threading, rate limits and deletion rules are open. |
| 16 | Role management and admin panel | Assigning `MODERATOR`/`ADMIN`, user/media moderation tooling | Slice 6 stores roles in `app_users.role` and enforces them server-side, but roles can only be assigned operationally (SQL). No API/UI for granting/revoking roles or an admin panel; assignment process and admin capabilities remain open. |
| 17 | Lost-pet report policy: expiry duration and renewal, photos for found/no-profile dogs, editing, found-pet handover, local notifications, abuse/reporting | Lost-pet module evolution | Slice 7 technical baseline: reports expire 30 days after publication (env `DOG_LOST_PETS_EXPIRY_DAYS`, 1..365); no renewal/reopen or edit; optional photo comes only from an explicitly linked own dog's profile (LOST reports); FOUND/no-profile reports have no photo upload; no in-app chat or contact exchange (users describe how to reach them via the app/profile); no emails/push or local alerts; author can close active reports. **Still open:** final expiry/renewal rules, photo policy for found dogs, verification/handover process, notification channels, abuse handling and moderation SLA (#4, #12, #14). |
| 18 | Community groups, comments, reactions, media, author profiles and abuse controls | Community module evolution after the chosen local-feed MVP | Slice 8 ships only the city-local text feed with pre-moderation, own-post statuses and author deletion; no separate group entities/joining, comments, reactions, media uploads, private messages, editing, notifications, reports, blocking or community rate limits. Owner profiles have no display name/avatar, so posts show the neutral label “Пользователь Doghood”; author id/email are never exposed. **Still open:** whether/when to add groups, comments, reactions, photos, author names, reporting/blocking/moderation tooling and rate limits (#4, #14). |

### Slice 2 assumptions that are not product decisions

- Sessions are opaque random tokens; only their SHA-256 hashes are stored.
- The browser keeps the token in React memory only (no `localStorage`, cookie or
  analytics). Reloading the page signs the user out.
- Logout revokes only the current session; there is no "log out everywhere" yet.
- The city list is four featured test cities by default with search across all
  cities of Russia; see slice 6 defaults below and open question #1.

### Slice 4 technical defaults that are not product decisions

- A profile photo is private by default (`publicProfile=false`); only the owner
  can upload it and enable/disable the public card. A hidden card and a missing
  dog both return `404 dog_not_found`. See `OPEN QUESTION #11`/#13 before
  treating the exposed field set as final.
- Health records require a completed owner profile only for reminders (for the
  city time zone); health journal entries themselves are owner-only and private.
- Recurring reminder completion advances in the city time zone captured at
  creation, preserves local wall-clock time across DST and clamps month ends.
  The product may later choose a different missed-occurrence policy.

### Slice 5 technical defaults that are not product decisions

- Nearby search defaults to a 5000 m radius; allowed ranges and paging limits
  are validation guards (radius 100–50000 m, limit 1–50, offset 0–10000), not
  product promises. Attribute filters use AND semantics over a controlled
  vocabulary; a missing attribute means unknown, never "no".
- Search returns only `USER_SUBMITTED`, `BUSINESS_CLAIMED` and
  `MODERATOR_VERIFIED`. Only `MODERATOR_VERIFIED` with a non-null
  `lastVerifiedAt` is displayed as verified; demo rows are excluded from that
  claim by a database constraint.
- All place endpoints require bearer auth for now. Exact browser geolocation is
  opt-in per click and never stored server-side; the Москва test-city center is
  only a fallback anchor. Neither choice settles open questions #1, #2 or #14.

### Slice 6 technical defaults that are not product decisions

- City directory source: `hflabs/city` (<https://github.com/hflabs/city>,
  accessed 2026-12-22), based on the Wikipedia list of cities of Russia,
  licensed CC BY-SA 4.0. Region labels, coordinates and IANA time zones are
  normalized; 1116 cities are stored (empty city names were resolved from the
  dataset's area/address fields and one subordinate settlement row was
  excluded). The four featured
  test cities are Москва, Санкт-Петербург, Новосибирск and Красноярск in that
  order; all other cities are reachable via search. This does not decide the
  final pilot city/district (#1) and is not a navigation/geocoding dataset.
- `GET /api/v1/cities` defaults to featured cities only; `q` max 80 chars and
  `limit` 1..50 are validation guards, not product promises. `PATCH
  /api/v1/me/city` changes only the city (locale and onboarding state stay).
- Place suggestions require a completed owner profile city and are bound to the
  city current at submission. Approving publishes as `MODERATOR_VERIFIED` with
  `lastVerifiedAt=now`; rejecting keeps the card hidden. Actual verification
  rules remain open (#4).
- Reviews require a published non-demo place, one per user per place, rating
  1..5 and trimmed text 10..2000 chars. New reviews are `NEEDS_REVIEW` until a
  moderator publishes or rejects them; averages use only published reviews and
  are rounded to one decimal. Missing pagination parameters default to limit 10;
  ranges are validation guards.
- Roles `USER`/`MODERATOR`/`ADMIN` are stored in the database; registration
  always creates `USER`; moderation endpoints require `MODERATOR` or `ADMIN`.
  Role assignment is operational only until role management is designed (#16).
- No rate limits, generic reports (`POST /api/v1/reports`), place photos or
  comments are implemented in slice 6 (#14, #15).

### Slice 7 technical defaults that are not product decisions

- All lost-pet endpoints require a bearer token. Reports are bound to the
  author's profile city at creation (`400 profile_city_required` without a
  completed city profile). The feed shows only active, non-expired reports of
  the caller's city; public detail is readable by any signed-in user with the id
  while the report is `ACTIVE`, `CLOSED` or effectively `EXPIRED`, and hidden
  (`404 lost_pet_report_not_found`) for `NEEDS_REVIEW`/`REJECTED`.
- `approxLat`/`approxLon` are optional and must be sent as a pair. The browser
  rounds geolocation-derived values and the server rounds any supplied values to
  two decimals (roughly 1 km); a database constraint rejects finer coordinates.
  No address, live location or exact coordinates are stored. Text
  `approximateArea` (2..200 chars) is always required.
- `dogId` is optional only for `LOST` reports and must reference the author's
  own dog (`404 dog_not_found` otherwise); `FOUND` with `dogId` is rejected
  (`400 validation_error`). When linked, `petName` is copied from the dog and
  the response shows only name, breed, sex and a 5-minute signed photo URL;
  toggling the dog's `publicProfile` is not required and not changed. Deleting
  the dog keeps the report with `petName` and `dog=null`.
- Lifecycle: created `NEEDS_REVIEW` → moderator `ACTIVE` (`publishedAt=now`,
  `expiresAt=now + 30 days` by default, configurable 1..365) or `REJECTED`;
  author `CLOSED` while active/non-expired; an `ACTIVE` report past `expiresAt`
  is read as effective `EXPIRED`, excluded from the feed and cannot be closed
  (`409 report_not_active`). Repeat moderator decisions return `409
  moderation_conflict`; audits are `LOST_PET_APPROVED`/`LOST_PET_REJECTED`.
  Limits (`limit` 1..50, `offset` 0..10000, trimmed lengths) are validation
  guards, not product promises.
- Out of scope for slice 7: report photos for found/no-profile dogs, editing or
  renewal, comments/chat, notifications, reports/abuse rate limits, and an
  admin UI. See open questions #4, #12, #14, #17.

### Slice 8 technical defaults that are not product decisions

- Chosen flow (#3): local groups/feed, implemented as a single city-local text
  feed where the profile city acts as the local community. All community
  endpoints require a bearer token; feed/create require a completed profile city
  (`400 profile_city_required`), while `GET .../mine` returns the caller's posts
  regardless of city. Timelines: posts are created `NEEDS_REVIEW` →
  moderator `PUBLISHED` (`publishedAt=moderatedAt=now`) or `REJECTED`; repeated
  decisions return `409 moderation_conflict`; audits are
  `COMMUNITY_POST_PUBLISHED`/`COMMUNITY_POST_REJECTED`. Post bodies are plain
  text, trimmed 10–2000 chars; no editing.
- Feed returns only `PUBLISHED` posts of the caller's city, newest publication
  first; `limit` defaults to 20 (1..50) and `offset` 0..10000 (invalid →
  `400 invalid_filter`). Author-only delete works in any status; missing and
  foreign posts return the same `404 post_not_found`; deleting removes the post
  from the feed and the moderation queue. Deleted post decisions return
  `404 post_not_found`.
- Author identity is not exposed in responses or the moderation queue; UI uses
  the neutral label “Пользователь Doghood” because owner profiles have no
  display name. No groups, join flows, comments, reactions, media, private
  messages or notifications are included; reports, blocking and rate limits are
  also not implemented (#4, #12, #14, #18).

Per `Doghood_OpenCode_Master_Prompt_2026.md`: if requirements conflict, stop and
ask; unknown product decisions are recorded here as `OPEN QUESTION`.
