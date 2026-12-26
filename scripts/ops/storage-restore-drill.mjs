#!/usr/bin/env node
// Restore-drill for a local MinIO bucket tar backup: verifies checksum and
// manifest, rejects unsafe archive paths, extracts into a temporary directory
// inside the MinIO container, compares file count/bytes/content fingerprint,
// then always removes the temporary directory. The live bucket is untouched.
import { readFileSync } from "node:fs";
import { basename } from "node:path";
import {
  BUCKET_NAME,
  CONTAINER_NAME,
  docker,
  dockerStream,
  ensureDockerContainer,
  nowStamp,
  parseArgs,
  requireMatch,
  verifyBackupFile,
} from "./lib.mjs";

const args = parseArgs(process.argv.slice(2));
if (typeof args.backup !== "string") {
  throw new Error("Usage: node scripts/ops/storage-restore-drill.mjs --backup <file.tar> [--container doghood-minio] [--bucket doghood-private]");
}
const container = requireMatch(args.container ?? process.env.DOG_BACKUP_STORAGE_CONTAINER ?? "doghood-minio", CONTAINER_NAME, "--container");
const bucket = requireMatch(args.bucket ?? process.env.DOG_BACKUP_STORAGE_BUCKET ?? "doghood-private", BUCKET_NAME, "--bucket");

await main();

async function main() {
  ensureDockerContainer(container);
  const { backupPath, manifest } = await verifyBackupFile(args.backup, "storage-minio-local");
  if (manifest.bucket !== bucket) {
    throw new Error("Backup bucket does not match --bucket");
  }

  // Validate archive entries before extracting anything inside the container.
  const archive = readFileSync(backupPath);
  const listing = docker(["exec", "-i", container, "tar", "-tf", "-"], { input: archive }).stdout;
  const entries = listing.split(/\r?\n/).filter(Boolean);
  if (entries.length === 0) {
    throw new Error("Backup archive is empty");
  }
  for (const entry of entries) {
    const segments = entry.split("/");
    if (entry.startsWith("/") || segments.includes("..")
        || (entry !== bucket && !entry.startsWith(`${bucket}/`))) {
      throw new Error("Backup archive contains an unsafe or unexpected path");
    }
  }
  let checks = 2; // checksum/manifest + safe archive listing

  const tempDir = `/tmp/doghood-storage-restore-drill-${nowStamp().toLowerCase()}`;
  let originalError = null;
  let result = null;
  try {
    docker(["exec", container, "mkdir", "-p", tempDir]);
    await dockerStream(
      ["exec", "-i", container, "tar", "-C", tempDir, "-xf", "-"],
      { stdinPath: backupPath },
    );
    const restoredPath = `${tempDir}/${bucket}`;
    docker(["exec", container, "test", "-d", restoredPath]);
    const fingerprint = bucketFingerprint(restoredPath);
    if (fingerprint.fileCount !== manifest.fileCount) {
      throw new Error("Restored file count does not match manifest");
    }
    checks += 1;
    if (fingerprint.totalBytes !== manifest.totalBytes) {
      throw new Error("Restored total bytes do not match manifest");
    }
    checks += 1;
    if (fingerprint.contentSha256 !== manifest.contentSha256) {
      throw new Error("Restored content fingerprint does not match manifest");
    }
    checks += 1;

    result = {
      ok: true,
      kind: "storage-restore-drill",
      backup: basename(backupPath),
      bucket,
      restoredFiles: fingerprint.fileCount,
      restoredBytes: fingerprint.totalBytes,
    };
  } catch (error) {
    originalError = error;
  } finally {
    try {
      docker(["exec", container, "rm", "-rf", tempDir]);
      const exists = docker(["exec", container, "test", "-e", tempDir], { allowFailure: true });
      if (exists.status === 0) {
        throw new Error("Temporary restore-drill directory was not removed");
      }
      checks += 1;
    } catch (cleanupError) {
      originalError = originalError
        ? new Error(`${originalError.message}; cleanup failed: ${cleanupError.message}`)
        : cleanupError;
    }
  }

  if (originalError) {
    throw originalError;
  }
  console.log(JSON.stringify({ ...result, checks }, null, 2));
}

function bucketFingerprint(path) {
  const script = `cd '${path}' && `
    + `n=$(find . -type f | wc -l | tr -d ' ') && `
    + `b=$(find . -type f -printf '%s\\n' | awk '{s+=$1} END {print s+0}') && `
    + `h=$(find . -type f -print0 | sort -z | xargs -0 -r sha256sum | sha256sum | cut -d' ' -f1) && `
    + `printf '%s %s %s' "$n" "$b" "$h"`;
  const { stdout } = docker(["exec", container, "sh", "-c", script]);
  const [count, bytes, hash] = stdout.trim().split(" ");
  const fileCount = Number(count);
  const totalBytes = Number(bytes);
  if (!Number.isFinite(fileCount) || !Number.isFinite(totalBytes) || !/^[0-9a-f]{64}$/.test(hash ?? "")) {
    throw new Error("Could not fingerprint the restored bucket");
  }
  return { fileCount, totalBytes, contentSha256: hash };
}
