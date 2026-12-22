# Open questions

Product decisions still required from the team. Do not silently invent answers.

| # | Question | Blocks | Current implementation status |
| --- | --- | --- | --- |
| 1 | First pilot city / district | Places seed, locale, nearby tests | Still open. The `Демо-город` row is **not** a pilot-city decision; it is explicitly `demo=true`. |
| 2 | Map/geocoding provider (coverage, license, price, attribution) | Map adapters, tile/attribution UI | Not implemented. |
| 3 | Single MVP social flow: walks/meetups **or** local groups/feed | Community module schema/API | Not implemented. |
| 4 | Moderation rules: SLA, appeal, rate limits, audit actions | Moderation queue | Not implemented. |
| 5 | Auth method and contact verification (email/phone/OAuth) | Production auth | Slice 2 technical assumption only: email + password (BCrypt) with an opaque 12-hour bearer token. No phone, OAuth or contact verification. |
| 6 | UI locales for pilot (RU only or RU + local language) | Copy/i18n | Slice 2 ships `ru` only; other locales are rejected by the API. |
| 7 | Demo fixtures policy and labelling in pilot builds | Test data/UX | Slice 2 has one explicitly labeled demo city; Playwright uses explicit API mocks. No invented places, clinics, reviews, ratings or activity. |
| 8 | Retention and account deletion/export policy | Privacy implementation | Not implemented. |
| 9 | S3-compatible storage provider for pilot/staging (local dev uses unmaintained `bitnamilegacy/minio` because official MinIO images are not publicly pullable here) | Attachment storage in deployment | Local infrastructure only; no production provider chosen. |
| 10 | Household access rules: invite model, roles, permission scopes, revocation and audit | Sharing dog profiles and health records | Slice 3 is owner-only. No household invitations are implemented yet. |
| 11 | Dog photo and private document policy: upload limits, MIME checks, antivirus, retention | Pet profile media and attachments | Slice 3 stores no photo. Photos/documents are deferred to the attachments slice. |

### Slice 2 assumptions that are not product decisions

- Sessions are opaque random tokens; only their SHA-256 hashes are stored.
- The browser keeps the token in React memory only (no `localStorage`, cookie or
  analytics). Reloading the page signs the user out.
- Logout revokes only the current session; there is no "log out everywhere" yet.
- The city list is deliberately minimal until `OPEN QUESTION #1` is answered.

Per `Doghood_OpenCode_Master_Prompt_2026.md`: if requirements conflict, stop and
ask; unknown product decisions are recorded here as `OPEN QUESTION`.
