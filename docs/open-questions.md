# Open questions

Product decisions still required from the team. Do not silently invent answers.

| # | Question | Blocks | Current implementation status |
| --- | --- | --- | --- |
| 1 | First pilot city / district | Places seed, locale, nearby tests | Still open. The single row returned by `/api/v1/cities` is **not** a pilot-city decision; it is explicitly `demo=true` and labelled as demo in the UI. |
| 2 | Map/geocoding provider (coverage, license, price, attribution) | Map adapters, tile/attribution UI | Not implemented. |
| 3 | Single MVP social flow: walks/meetups **or** local groups/feed | Community module schema/API | Not implemented. |
| 4 | Moderation rules: SLA, appeal, rate limits, audit actions | Moderation queue | Not implemented. |
| 5 | Auth method and contact verification (email/phone/OAuth) | Production auth | Slice 2 technical assumption only: email + password (BCrypt) with an opaque 12-hour bearer token. No phone, OAuth or contact verification. |
| 6 | UI locales for pilot (RU only or RU + local language) | Copy/i18n | Slice 2 ships `ru` only; other locales are rejected by the API. |
| 7 | Demo fixtures policy and labelling in pilot builds | Test data/UX | Slice 2 has one explicitly labeled demo city; Playwright uses explicit API mocks. No invented places, clinics, reviews, ratings or activity. |
| 8 | Retention and account deletion/export policy | Privacy implementation | Not implemented at account level. Slice 4 deletes a dog's stored photo/attachment objects when the photo, health entry or dog is deleted; full account deletion/export is still open. |
| 9 | S3-compatible storage provider for pilot/staging (local dev uses unmaintained `bitnamilegacy/minio` because official MinIO images are not publicly pullable here) | Attachment storage in deployment | Slice 4 uses the S3-compatible AWS SDK v2 against MinIO locally (`DOG_STORAGE_*` overrides). No production provider chosen. |
| 10 | Household access rules: invite model, roles, permission scopes, revocation and audit | Sharing dog profiles and health records | Slice 3/4 are owner-only. No household invitations are implemented yet. |
| 11 | Dog photo and private document policy: upload limits, MIME checks, antivirus, moderation, EXIF stripping, retention | Pet profile media and health attachments | Slice 4 implements the technical baseline: JPEG/PNG/WebP ≤10 MB for profile photos (PDF rejected for photos), JPEG/PNG/WebP/PDF ≤10 MB for health attachments, server-side signature detection, private objects, 5-minute signed URLs, owner-only access and cleanup on replace/delete. **Still open:** antivirus/scanning, moderation of photos, EXIF/location stripping, retention windows and legal policy. |
| 12 | Notification delivery channels (email/push) and preference controls | Reminder delivery | Slice 4 stores reminders, shows them on the home screen and records completion history only. No email/push sending or preference UI yet; deferred to slice 9. |
| 13 | Public dog card discovery and abuse controls | How other users find public cards; search/rate limits/reporting | Slice 4 provides an opt-in public card at `GET /api/v1/public/dogs/{id}` (frontend `/dogs/{id}`) exposing only name, photo, breed, sex and age in months. There is no public directory, search, reporting or rate limiting yet; those depend on later slices. |

### Slice 2 assumptions that are not product decisions

- Sessions are opaque random tokens; only their SHA-256 hashes are stored.
- The browser keeps the token in React memory only (no `localStorage`, cookie or
  analytics). Reloading the page signs the user out.
- Logout revokes only the current session; there is no "log out everywhere" yet.
- The city list is deliberately minimal until `OPEN QUESTION #1` is answered.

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

Per `Doghood_OpenCode_Master_Prompt_2026.md`: if requirements conflict, stop and
ask; unknown product decisions are recorded here as `OPEN QUESTION`.
