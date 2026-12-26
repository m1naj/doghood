#!/usr/bin/env node
// Local/staging backup for the Docker Compose PostgreSQL+PostGIS container.
// Creates a custom-format dump, .sha256 and manifest under backups/postgres.
// Backups contain private user data: keep them encrypted and out of git.
import { statSync } from "node:fs";
import { join } from "node:path";
import {
  CONTAINER_NAME,
  SQL_IDENTIFIER,
  docker,
  dockerStream,
  ensureDockerContainer,
  parseArgs,
  prepareOutDir,
  psql,
  requireMatch,
  sha256File,
  nowStamp,
  writeBackupMetadata,
} from "./lib.mjs";

const args = parseArgs(process.argv.slice(2));
const container = requireMatch(args.container ?? process.env.DOG_BACKUP_DB_CONTAINER ?? "doghood-db", CONTAINER_NAME, "--container");
const user = requireMatch(args.user ?? process.env.DOG_BACKUP_DB_USER ?? "doghood", SQL_IDENTIFIER, "--user");
const database = requireMatch(args.database ?? process.env.DOG_BACKUP_DB_NAME ?? "doghood", SQL_IDENTIFIER, "--database");
const outDir = prepareOutDir(args["out-dir"] ?? process.env.DOG_BACKUP_DIR ?? "backups/postgres");

await main();

async function main() {
  ensureDockerContainer(container);

  const stamp = nowStamp();
  const fileName = `${database}-${stamp}.dump`;
  const backupPath = join(outDir, fileName);

  const tables = splitList(psql(container, user, database,
    "SELECT string_agg(tablename, ',' ORDER BY tablename) FROM pg_tables WHERE schemaname = 'public'"));
  const extensions = splitList(psql(container, user, database,
    "SELECT string_agg(extname, ',' ORDER BY extname) FROM pg_extension"));
  const flywayLatestVersion = psql(container, user, database,
    "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1");
  const flywayHistoryCount = Number(psql(container, user, database,
    "SELECT count(*) FROM flyway_schema_history"));
  const anchorCounts = {
    cities: Number(psql(container, user, database, "SELECT count(*) FROM cities")),
    placeCategories: Number(psql(container, user, database, "SELECT count(*) FROM place_categories")),
  };
  const postgresVersion = psql(container, user, database, "SHOW server_version");
  const pgDumpVersion = docker(["exec", container, "pg_dump", "--version"]).stdout.trim();

  await dockerStream(
    [
      "exec",
      container,
      "pg_dump",
      "-U",
      user,
      "-d",
      database,
      "--format=custom",
      "--compress=6",
      "--no-password",
    ],
    { stdoutPath: backupPath },
  );

  const sizeBytes = statSync(backupPath).size;
  if (sizeBytes <= 0) {
    throw new Error("pg_dump produced an empty backup");
  }
  const sha256 = await sha256File(backupPath);
  const manifest = {
    kind: "postgres",
    formatVersion: 1,
    scope: "docker-compose-postgres",
    createdAt: new Date().toISOString(),
    fileName,
    sizeBytes,
    sha256,
    database,
    postgresVersion,
    pgDumpVersion,
    flywayLatestVersion,
    flywayHistoryCount,
    tables,
    extensions,
    anchorCounts,
  };
  const { manifestPath, checksumPath } = await writeBackupMetadata({ backupPath, manifest });

  console.log(JSON.stringify({
    ok: true,
    kind: "postgres-backup",
    backupPath,
    manifestPath,
    checksumPath,
    sizeBytes,
    sha256,
    flywayLatestVersion,
    tables: tables.length,
    anchorCounts,
  }, null, 2));
}

function splitList(raw) {
  return raw === "" ? [] : raw.split(",").sort();
}
