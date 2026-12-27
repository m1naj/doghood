# Operations — backup / restore drill and production runbook

Status: P3-4 (2026-12-26). Application visual design is still a separate phase.
This document is the operational reference for backups and restore drills; the
launch-readiness overview lives in [launch-readiness.md](launch-readiness.md).

> **Backups contain private user data and private files.** Never commit backup
> artifacts (`backups/` is gitignored), send them through chat/email, or log
> their contents. In production store copies encrypted, access-controlled and
> offsite, with keys in a secret manager/KMS.

## 1. What is implemented in the repository (local/staging drill tools)

The scripts under `scripts/ops/` use only Node built-ins + the Docker CLI and
target the local Docker Compose topology (`doghood-db` PostgreSQL+PostGIS and
`doghood-minio`). They are for repeatable drills and staging verification; they
are **not** a substitute for a production managed-backup/PITR or S3 replication
policy (see section 4).

### PostgreSQL backup

```bash
node scripts/ops/db-backup.mjs \
  [--container doghood-db] [--user doghood] [--database doghood] \
  [--out-dir backups/postgres]
```

- Runs `pg_dump --format=custom --compress=6 --no-password` inside the database
  container and streams the dump directly to a file (no shell interpolation of
  data, identifiers validated).
- Writes three files: `doghood-<UTC timestamp>.dump`,
  `...dump.sha256` and `...dump.manifest.json`.
- The manifest records PostgreSQL/pg_dump versions, the latest successful
  Flyway version and history count, sorted public table names, installed
  extensions and stable anchor counts (`cities`, `place_categories`) — never
  secrets or row contents. `sha256` is computed over the dump file.
- Default output: `backups/postgres` (gitignored). Env overrides:
  `DOG_BACKUP_DB_CONTAINER`, `DOG_BACKUP_DB_USER`, `DOG_BACKUP_DB_NAME`,
  `DOG_BACKUP_DIR`.
- `pg_dump` takes a consistent snapshot, but manifest anchor counts are read
  around the dump. Run drills when writes are paused/low; anchor tables are
  reference data and normally stable.

### PostgreSQL restore drill

```bash
node scripts/ops/db-restore-drill.mjs \
  --backup backups/postgres/doghood-<timestamp>.dump \
  [--container doghood-db] [--user doghood]
```

1. Verifies backup file name/size/SHA-256 against both the manifest and the
   `.sha256` file before touching the database. Tampered or incomplete backups
   are rejected.
2. Creates a fresh temporary database named
   `doghood_restore_drill_<UTC timestamp>` in the same container (only names
   with that prefix are ever dropped). The source database is never modified.
3. Restores with `pg_restore --no-owner --no-privileges --exit-on-error`.
4. Verifies restored public table list, extensions, latest Flyway version and
   history count, anchor counts (`cities`, `place_categories`) and that PostGIS
   is functional (`postgis_lib_version()`).
5. Always terminates connections and drops the temporary database in `finally`,
   even after a failed restore, and confirms the temporary database is gone.
6. Prints a JSON summary with the number of checks (9 on success). Any mismatch
   exits non-zero; the source database remains untouched.

Exit codes are non-zero on failure and no secret values are printed.

### Local MinIO bucket backup and restore drill

```bash
node scripts/ops/storage-backup.mjs \
  [--container doghood-minio] [--bucket doghood-private] \
  [--out-dir backups/storage]

node scripts/ops/storage-restore-drill.mjs \
  --backup backups/storage/doghood-private-<timestamp>.tar \
  [--container doghood-minio] [--bucket doghood-private]
```

- `storage-backup.mjs` streams a tar of the compose MinIO bucket directory
  (`/bitnami/minio/data/<bucket>`), records archive SHA-256, file count, total
  bytes and a content fingerprint (hash of sorted per-file SHA-256 values) in
  `.sha256`/`.manifest.json` files under gitignored `backups/storage`.
  Env overrides: `DOG_BACKUP_STORAGE_CONTAINER`,
  `DOG_BACKUP_STORAGE_BUCKET`, `DOG_BACKUP_STORAGE_DIR`.
- `storage-restore-drill.mjs` verifies manifest/checksum, validates that every
  archive entry is under the expected bucket directory (rejects absolute/`..`
  paths), extracts into a temporary directory inside the container, compares
  file count/total bytes/content fingerprint, and always removes the temporary
  directory. It never touches the live bucket. Success reports 6 checks.
- **Scope warning:** this is a filesystem drill for local compose MinIO only.
  It is not how production S3 data should be backed up or restored.

### Re-running the live verification

The slice was verified against the real local PostgreSQL + MinIO containers
with a synthetic object, including corrupted-backup rejection and cleanup:
**35 live assertions passed**, zero temporary databases/directories/synthetic
objects left (`p34` live check, 2026-12-26). Full application checks were rerun
separately after the slice (see README P3-4 section).

## 2. Recommended drill procedure

- Run a backup and restore drill before every production migration, on a regular
  schedule (recommended monthly for the pilot; more often before launch), and
  after changes to backup infrastructure.
- For the local/staging drill it is safe to run the scripts while the backend is
  stopped or idle. The restore drill always uses a temporary database/temp
  directory and cleans up after itself.
- Record in the ops journal: timestamp, backup name/SHA-256, Flyway version,
  restored anchor counts, result, operator, duration. Never record secrets.
- A successful checksum alone is not a restore test: require the restore drill
  plus (for production) an application smoke test against the isolated restored
  environment.

## 3. Restore safety rules

- Never restore over the live production database or bucket during a drill.
- Restore databases into a new isolated instance/database with restricted
  network access and credentials from the secret manager; verify, then destroy
  the restored instance after the retention window for the drill.
- Restore storage into a separate bucket/prefix first; validate object count,
  checksums/keys and application references before any cutover.
- If a restore follows a security incident, rotate database/S3/SMTP/Telegram/
  VAPID/pepper secrets before bringing restored data back online.
- Keep backups encrypted at rest and in transit; separate the backup
  credentials from the runtime credentials; log and alert on backup/restore
  access.

## 4. Production backup requirements (external provider work, still open)

These remain deployment/provider tasks and cannot be completed by repository
code alone:

1. **PostgreSQL:** managed PostgreSQL with automated encrypted backups and
   point-in-time recovery (WAL archiving), offsite/cross-region copy, retention
   and deletion policy, restore into an isolated instance, then Flyway/schema/
   PostGIS/anchor checks plus an application smoke test. Decide RPO/RTO targets
   and retention (for example daily/weekly/monthly tiers) as a product/ops
   decision. Prefer provider PITR over self-managed scripts; if self-hosting,
   use a WAL archiving tool and monitor archive failures.
2. **Object storage (S3-compatible):** enable bucket versioning, private ACL/
   block-public-access, encryption, lifecycle rules, and provider replication/
   backup or a scheduled cross-bucket copy; keep quarantine prefix coverage;
   perform a restore drill into a separate bucket and verify keys referenced by
   the database. Reconcile orphaned objects after failed post-commit deletions
   (still an open operational follow-up).
3. **Secrets/config:** production values come from a secret manager; the
   P3-3 `prod` readiness guard validates configuration shape but not provider
   reachability. Store the P3-3 `.env.production.example`-equivalent secrets
   outside the repository.
4. **Monitoring and alerts:** backup job failures, WAL archive lag, restore
   drill failures, SMTP/VAPID/Telegram delivery failures, ClamAV health and
   signature age, S3 errors and disk/DB capacity. Define on-call ownership and
   escalation for moderation SLA breaches.
5. **Media/AV operations:** production ClamAV (or provider) signature update
   monitoring, quarantine retention/purge policy and human media moderation
   staffing; these are documented as open in `launch-readiness.md`.
6. **Telegram phone verification:** in local development the backend is not
   reachable from Telegram servers; register a public HTTPS webhook before
   testing the bot:
   `node scripts/ops/telegram-webhook.mjs set --url https://<public-host>/api/v1/telegram/webhook`
   (secret comes from `DOG_TELEGRAM_WEBHOOK_SECRET`; `info` shows pending
   updates and the last delivery error without printing secrets). The
   `request_contact` «Поделиться номером» button is sent only after Telegram
   delivers `/start <token>` to the webhook.

## 4a. Production-shaped Docker stack and smoke (P0-05)

The repository now contains an example single-VM/staging topology:

- `backend/Dockerfile` (Maven build, Temurin 21 runtime, non-root user);
- `frontend/Dockerfile` (Next.js standalone output, non-root user);
- `docker-compose.prod.example.yml` (API, web, ClamAV, Caddy HTTPS proxy);
  PostgreSQL, S3, SMTP, Telegram, VAPID, monitoring and DNS remain external
  provider services configured through environment variables;
- `deploy/Caddyfile` routes `/api/*` to the API and everything else to the web
  app; `SERVER_FORWARD_HEADERS_STRATEGY=framework` is set for the internal proxy;
- `scripts/ops/smoke.mjs` checks `/api/v1/health`, the Novosibirsk launch city,
  place categories, privacy of `GET /api/v1/admin/launch-readiness`, `/login`
  (including security headers) and `/rules`.

Example (use a real secret file outside git; `.env.production` and
`deploy/.env.production` are ignored):

```bash
cp .env.production.example deploy/.env.production
# edit deploy/.env.production: APP_DOMAIN, provider credentials, HTTPS URLs
docker compose --env-file deploy/.env.production \
  -f docker-compose.prod.example.yml up -d --build
node scripts/ops/smoke.mjs --api https://app.your-domain.example --web https://app.your-domain.example
```

`docker compose ... config` and local image builds were verified; **the stack
has not been run against real providers/domain yet (P0-06)**. Do not call
production ready until the real SMTP/Push/Telegram/geocoder/restore checks and
the smoke pass on staging. Caddy terminates TLS; keep the API/web ports private
and use `SPRING_PROFILES_ACTIVE=prod` so the readiness guard fails fast on
placeholders/defaults.

## 5. Related checks

- Backend configuration guard and readiness report: README P3-3 /
  `.env.production.example`.
- Real place import: README P3-2 (no fabricated places).
- Pilot city: README P3-1 / `docs/launch-readiness.md`.
