#!/usr/bin/env node
// Restore-drill for a PostgreSQL backup: verifies SHA-256/manifest, restores
// into a new temporary database in the same container, verifies schema/Flyway/
// PostGIS/anchor data against the manifest, then always drops the temporary
// database. The source database is never modified.
import { basename } from "node:path";
import {
  CONTAINER_NAME,
  SQL_IDENTIFIER,
  dockerStream,
  ensureDockerContainer,
  parseArgs,
  psql,
  requireMatch,
  verifyBackupFile,
  nowStamp,
} from "./lib.mjs";

const args = parseArgs(process.argv.slice(2));
if (typeof args.backup !== "string") {
  throw new Error("Usage: node scripts/ops/db-restore-drill.mjs --backup <file.dump> [--container doghood-db] [--user doghood]");
}
const container = requireMatch(args.container ?? process.env.DOG_BACKUP_DB_CONTAINER ?? "doghood-db", CONTAINER_NAME, "--container");
const user = requireMatch(args.user ?? process.env.DOG_BACKUP_DB_USER ?? "doghood", SQL_IDENTIFIER, "--user");

await main();

async function main() {
  ensureDockerContainer(container);
  const { backupPath, manifest } = await verifyBackupFile(args.backup, "postgres");

  const tempDatabase = requireMatch(
    `doghood_restore_drill_${nowStamp().toLowerCase()}`,
    SQL_IDENTIFIER,
    "temporary database name",
  );
  if (!tempDatabase.startsWith("doghood_restore_drill_")) {
    throw new Error("Refusing to use a non-drill database name");
  }

  let checks = 1; // verified backup checksum + manifest
  let created = false;
  let originalError = null;
  let result = null;

  try {
    psql(container, user, "postgres", `CREATE DATABASE "${tempDatabase}"`);
    created = true;

    await dockerStream(
      [
        "exec",
        "-i",
        container,
        "pg_restore",
        "-U",
        user,
        "-d",
        tempDatabase,
        "--no-owner",
        "--no-privileges",
        "--exit-on-error",
      ],
      { stdinPath: backupPath },
    );

    const restoredTables = splitList(psql(container, user, tempDatabase,
      "SELECT string_agg(tablename, ',' ORDER BY tablename) FROM pg_tables WHERE schemaname = 'public'"));
    expectEqual(restoredTables.join(","), manifest.tables.join(","), "restored table list matches manifest");
    checks += 1;

    const restoredExtensions = splitList(psql(container, user, tempDatabase,
      "SELECT string_agg(extname, ',' ORDER BY extname) FROM pg_extension"));
    expectEqual(restoredExtensions.join(","), manifest.extensions.join(","), "restored extensions match manifest");
    checks += 1;

    const flywayLatest = psql(container, user, tempDatabase,
      "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1");
    expectEqual(flywayLatest, manifest.flywayLatestVersion, "restored Flyway latest version matches manifest");
    checks += 1;

    const flywayCount = Number(psql(container, user, tempDatabase,
      "SELECT count(*) FROM flyway_schema_history"));
    expectEqual(flywayCount, manifest.flywayHistoryCount, "restored Flyway history count matches manifest");
    checks += 1;

    const cities = Number(psql(container, user, tempDatabase, "SELECT count(*) FROM cities"));
    expectEqual(cities, manifest.anchorCounts.cities, "restored cities count matches manifest");
    checks += 1;

    const categories = Number(psql(container, user, tempDatabase, "SELECT count(*) FROM place_categories"));
    expectEqual(categories, manifest.anchorCounts.placeCategories, "restored place_categories count matches manifest");
    checks += 1;

    const postgisVersion = psql(container, user, tempDatabase, "SELECT postgis_lib_version()");
    if (!postgisVersion) {
      throw new Error("PostGIS is not functional in the restored database");
    }
    checks += 1;

    result = {
      ok: true,
      kind: "postgres-restore-drill",
      backup: basename(backupPath),
      restoredSizeBytes: manifest.sizeBytes,
      flywayLatestVersion: manifest.flywayLatestVersion,
      cities,
      checks,
    };
  } catch (error) {
    originalError = error;
  } finally {
    if (created) {
      try {
        psql(container, user, "postgres",
          `SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '${tempDatabase}' AND pid <> pg_backend_pid()`);
        psql(container, user, "postgres", `DROP DATABASE IF EXISTS "${tempDatabase}"`);
        const exists = psql(container, user, "postgres",
          `SELECT count(*) FROM pg_database WHERE datname = '${tempDatabase}'`);
        if (exists !== "0") {
          throw new Error("Temporary restore-drill database was not dropped");
        }
        checks += 1;
      } catch (cleanupError) {
        originalError = originalError
          ? new Error(`${originalError.message}; cleanup failed: ${cleanupError.message}`)
          : cleanupError;
      }
    }
  }

  if (originalError) {
    throw originalError;
  }
  console.log(JSON.stringify({ ...result, checks, tempDatabaseDropped: true }, null, 2));
}

function expectEqual(actual, expected, message) {
  if (actual !== expected) {
    throw new Error(`Restore verification failed: ${message}`);
  }
}

function splitList(raw) {
  return raw === "" ? [] : raw.split(",").sort();
}
