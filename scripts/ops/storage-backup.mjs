#!/usr/bin/env node
// Local Docker Compose MinIO bucket backup (filesystem tar). This is a drill
// tool for the compose volume, not a replacement for production S3 versioning,
// replication or provider backups. Backups contain private user data.
import { statSync } from "node:fs";
import { join } from "node:path";
import {
  BUCKET_NAME,
  CONTAINER_NAME,
  docker,
  dockerStream,
  ensureDockerContainer,
  nowStamp,
  parseArgs,
  prepareOutDir,
  requireMatch,
  sha256File,
  writeBackupMetadata,
} from "./lib.mjs";

const args = parseArgs(process.argv.slice(2));
const container = requireMatch(args.container ?? process.env.DOG_BACKUP_STORAGE_CONTAINER ?? "doghood-minio", CONTAINER_NAME, "--container");
const bucket = requireMatch(args.bucket ?? process.env.DOG_BACKUP_STORAGE_BUCKET ?? "doghood-private", BUCKET_NAME, "--bucket");
const dataRoot = "/bitnami/minio/data";
const outDir = prepareOutDir(args["out-dir"] ?? process.env.DOG_BACKUP_STORAGE_DIR ?? "backups/storage");

await main();

async function main() {
  ensureDockerContainer(container);
  docker(["exec", container, "test", "-d", `${dataRoot}/${bucket}`]);

  const stamp = nowStamp();
  const fileName = `${bucket}-${stamp}.tar`;
  const backupPath = join(outDir, fileName);
  const fingerprint = bucketFingerprint(`${dataRoot}/${bucket}`);

  await dockerStream(
    ["exec", container, "tar", "-C", dataRoot, "-cf", "-", bucket],
    { stdoutPath: backupPath },
  );

  const sizeBytes = statSync(backupPath).size;
  if (sizeBytes <= 0) {
    throw new Error("tar produced an empty backup");
  }
  const sha256 = await sha256File(backupPath);
  const manifest = {
    kind: "storage-minio-local",
    formatVersion: 1,
    scope: "docker-compose-local-minio",
    createdAt: new Date().toISOString(),
    fileName,
    sizeBytes,
    sha256,
    bucket,
    fileCount: fingerprint.fileCount,
    totalBytes: fingerprint.totalBytes,
    contentSha256: fingerprint.contentSha256,
  };
  const { manifestPath, checksumPath } = await writeBackupMetadata({ backupPath, manifest });

  console.log(JSON.stringify({
    ok: true,
    kind: "storage-backup",
    backupPath,
    manifestPath,
    checksumPath,
    sizeBytes,
    sha256,
    bucket,
    fileCount: manifest.fileCount,
    totalBytes: manifest.totalBytes,
  }, null, 2));
}

function bucketFingerprint(path) {
  // Paths and names are validated; no user data is printed.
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
    throw new Error("Could not fingerprint the MinIO bucket");
  }
  return { fileCount, totalBytes, contentSha256: hash };
}
