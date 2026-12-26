# Security / release audit — closed pilot

Status: P3-5 (2026-12-26). This is an engineering self-audit plus the hardening
implemented in the repository; it is **not** an independent penetration test or
legal review. Application visual design remains the next phase.

## 1. Implemented in P3-5 (release hardening)

### Backend API headers (`SecurityConfig`)
All API responses (including `401`/`403` error envelopes) now send:
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: DENY`
- `Referrer-Policy: no-referrer`
- `Permissions-Policy: camera=(), microphone=(), geolocation=()`
- `Strict-Transport-Security: max-age=31536000; includeSubDomains` on secure
  requests (Spring Security writes HSTS only when the request is seen as HTTPS;
  terminate TLS at the reverse proxy and configure trusted forwarded headers at
  the server/container level).

### Frontend headers (`next.config.ts`)
Every Next.js response sends:
- `X-Content-Type-Options: nosniff`
- `X-Frame-Options: DENY`
- `Referrer-Policy: strict-origin-when-cross-origin` (keeps the origin for OSM
  tile attribution/usage; never sends full URLs/query strings cross-origin)
- `Permissions-Policy: camera=(), microphone=(), geolocation=()` (the app does
  not enable browser geolocation automatically; revisit if that changes)
- `Cross-Origin-Opener-Policy: same-origin`

### Tests
- `SecurityHeadersIntegrationTest` asserts headers on public `GET /api/v1/health`
  and protected `GET /api/v1/me` (`401`).
- Playwright `tests/security-headers.spec.ts` asserts headers and page rendering
  on `/login` in both mobile and desktop projects.
- Full slice verification (2026-12-26): backend `./mvnw -B verify` **131 tests,
  0 failures/errors**; full Playwright **186 passed**; frontend
  typecheck/lint/build clean.
- `npm audit` (2026-12-26): **0 vulnerabilities** across 406 total dependencies
  (20 production / 336 dev / 72 optional / 0 peer), `EXIT=0` for both all and
  `--omit=dev`.

## 2. Existing controls checked in the repository

- **Authentication:** email + password with BCrypt, email confirmation required
  before login, opaque bearer sessions with server-side expiry/revocation,
  unverified accounts cannot obtain a session; no token in localStorage/cookies.
  The bearer token lives in tab-scoped `sessionStorage` (survives reload/hard
  navigation in the same tab, revalidated via `GET /api/v1/me`; cleared on
  logout, deletion and tab close).
- **Authorization/IDOR:** server-side ownership checks and integration tests
  across dogs, health/attachments, household roles, lost pets, community
  posts/comments/photos/reactions, place suggestions/reviews/comments/photos,
  follows/blocking, profiles, exports/erasure; moderation routes are
  `MODERATOR|ADMIN`, admin routes `ADMIN` only; role changes never grant/remove
  `ADMIN` by API.
- **Uploads/media:** magic-byte/format checks, 10 MB limit, fail-closed ClamAV
  scanning, EXIF/GPS/comment stripping, private S3 storage with short-lived
  signed URLs, quarantine metadata-only admin views and purge.
- **Abuse/anti-scraping:** DB-backed fixed-window rate limits with HMAC-hashed
  identifiers (no raw IP/email/user ids in the bucket table/logs), dedicated
  public-search/card buckets, trusted-publisher bypass constrained to defined
  content types; place photos always pre-moderated.
- **Privacy/logging:** unified `{code,message}` errors without stack traces or
  submitted values; no raw PII/tokens/passwords in logs; account export/erasure
  with tombstoned identities; `Ready` readiness report never returns secret
  values.
- **Configuration/deployment:** `.env` ignored, `.env.production.example` with
  placeholders only, `prod` fail-fast readiness guard (P3-3) rejects local
  defaults/unsafe flags and disables API docs by default; CORS configured by
  `DOG_CORS_ALLOWED_ORIGINS`; missing resources return unified `404 not_found`.
- **Backup/restore:** checksum/manifest backup tools and isolated restore drills
  with guaranteed temp cleanup (P3-4); local MinIO tar is explicitly a drill
  tool, not a production S3 backup.

## 3. Open release items (external / owner / ops)

1. **TLS/reverse proxy:** production HTTPS termination, HSTS at the edge,
   trusted forwarded-header configuration, WAF/edge rate limits and CDN caching
   policy; HSTS preload is a deliberate domain policy decision.
2. **CSP:** no Content-Security-Policy is set yet. Next.js inline scripts, the
   service worker and OSM/Leaflet tile origins need a nonce/hash-based CSP design
   and browser tests before enabling; consider `Content-Security-Policy-Report-Only`
   first. Do not enable a blocking policy without verifying maps, push and PWA.
3. **Backend dependency/licence audit:** `npm audit` is clean, but Maven has no
   OWASP Dependency-Check/Snyk/SBOM gate in CI yet; add backend SCA and licence
   review (Spring Boot 4.2.1, PostgreSQL driver, AWS SDK v2, jjwt/WebPush etc.)
   before public launch.
4. **Providers/operations:** real SMTP + SPF/DKIM/DMARC, managed PostgreSQL
   encrypted backups/PITR, S3 versioning/replication, SMTP/VAPID/Telegram/S3
   credential rotation and monitoring — see `docs/operations.md` and
   `docs/launch-readiness.md`.
5. **Admin security:** `ADMIN` remains assigned by operational SQL; define
   dual-control/onboarding/offboarding and consider 2FA for admins (not in the
   current auth slice). Review admin audit-log retention/export.
6. **Legal/privacy:** final privacy policy/consent wording, retention/grace
   period, processor agreements, OSM/ODbL attribution wording and with whom
   permitted Novosibirsk place data may be shared. No fabricated places.
7. **Independent verification:** external penetration test/IDOR retest and
   load/soak test before opening beyond the closed pilot; run the restore drill
   in the real production topology, not only local compose.
8. **Browser policy side effects:** `Permissions-Policy` currently denies
   geolocation/camera/microphone; if a future feature needs browser geolocation
   (maps), update the policy and tests deliberately. `X-Frame-Options: DENY`
   means the app cannot be embedded in iframes by design.
