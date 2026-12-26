import { createHash } from "node:crypto";
import { createReadStream, createWriteStream, existsSync, mkdirSync, readFileSync, statSync, writeFileSync, rmSync } from "node:fs";
import { basename, dirname, resolve } from "node:path";
import { spawn, spawnSync } from "node:child_process";
import { pipeline } from "node:stream/promises";

export const CONTAINER_NAME = /^[A-Za-z0-9][A-Za-z0-9_.-]*$/;
export const SQL_IDENTIFIER = /^[A-Za-z_][A-Za-z0-9_]{0,62}$/;
export const BUCKET_NAME = /^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$/;

export function parseArgs(argv) {
  const args = {};
  for (let index = 0; index < argv.length; index += 1) {
    const token = argv[index];
    if (!token.startsWith("--")) {
      throw new Error(`Unexpected argument: ${token}`);
    }
    const key = token.slice(2);
    const next = argv[index + 1];
    if (next === undefined || next.startsWith("--")) {
      args[key] = true;
    } else {
      args[key] = next;
      index += 1;
    }
  }
  return args;
}

export function requireMatch(value, pattern, label) {
  if (typeof value !== "string" || !pattern.test(value)) {
    throw new Error(`${label} has an invalid format`);
  }
  return value;
}

export function docker(args, { input, allowFailure = false } = {}) {
  const result = spawnSync("docker", args, {
    input,
    encoding: "utf8",
    maxBuffer: 32 * 1024 * 1024,
  });
  if (result.error) {
    throw result.error;
  }
  if (result.status !== 0 && !allowFailure) {
    const detail = (result.stderr || "").trim().slice(0, 600);
    throw new Error(`docker ${args.slice(0, 2).join(" ")} failed (exit ${result.status}): ${detail}`);
  }
  return { status: result.status, stdout: result.stdout ?? "", stderr: result.stderr ?? "" };
}

export function psql(container, user, database, sql) {
  const { stdout } = docker([
    "exec",
    container,
    "psql",
    "-U",
    user,
    "-d",
    database,
    "-v",
    "ON_ERROR_STOP=1",
    "-tAc",
    sql,
  ]);
  return stdout.trim();
}

export function ensureDockerContainer(container) {
  requireMatch(container, CONTAINER_NAME, "container");
  const { stdout } = docker(["inspect", "-f", "{{.State.Running}}", container]);
  if (stdout.trim() !== "true") {
    throw new Error(`Docker container ${container} is not running`);
  }
}

/**
 * Runs `docker ...` with optional file stdin/stdout streaming so large dumps
 * and archives never pass through strings or logs.
 */
export async function dockerStream(args, { stdinPath, stdoutPath } = {}) {
  const child = spawn("docker", args, {
    stdio: [stdinPath ? "pipe" : "ignore", stdoutPath ? "pipe" : "ignore", "pipe"],
  });
  let stderr = "";
  child.stderr.setEncoding("utf8");
  child.stderr.on("data", (chunk) => {
    if (stderr.length < 16_000) {
      stderr += chunk;
    }
  });
  const close = new Promise((resolveClose, rejectClose) => {
    child.on("error", rejectClose);
    child.on("close", (code) => resolveClose(code));
  });
  const io = [];
  if (stdinPath) {
    io.push(pipeline(createReadStream(stdinPath), child.stdin));
  }
  if (stdoutPath) {
    io.push(pipeline(child.stdout, createWriteStream(stdoutPath)));
  }
  try {
    const [code] = await Promise.all([close, ...io]);
    if (code !== 0) {
      throw new Error(`docker ${args.slice(0, 2).join(" ")} failed (exit ${code}): ${stderr.trim().slice(0, 600)}`);
    }
  } catch (error) {
    if (child.exitCode === null) {
      child.kill();
    }
    if (stdoutPath) {
      try { rmSync(stdoutPath, { force: true }); } catch { /* ignore */ }
    }
    throw error;
  }
}

export function nowStamp() {
  return new Date().toISOString().replace(/[-:.]/g, "");
}

export function prepareOutDir(path) {
  const resolved = resolve(path);
  mkdirSync(resolved, { recursive: true });
  return resolved;
}

export async function sha256File(path) {
  const hash = createHash("sha256");
  for await (const chunk of createReadStream(path)) {
    hash.update(chunk);
  }
  return hash.digest("hex");
}

export async function writeBackupMetadata({ backupPath, manifest }) {
  const checksumPath = `${backupPath}.sha256`;
  writeFileSync(checksumPath, `${manifest.sha256}  ${basename(backupPath)}\n`, "utf8");
  const manifestPath = `${backupPath}.manifest.json`;
  writeFileSync(manifestPath, `${JSON.stringify(manifest, null, 2)}\n`, "utf8");
  return { checksumPath, manifestPath };
}

export async function verifyBackupFile(backupPathArg, expectedKind) {
  const backupPath = resolve(backupPathArg);
  if (!existsSync(backupPath)) {
    throw new Error(`Backup file not found: ${backupPath}`);
  }
  const manifestPath = `${backupPath}.manifest.json`;
  const checksumPath = `${backupPath}.sha256`;
  if (!existsSync(manifestPath) || !existsSync(checksumPath)) {
    throw new Error("Backup manifest or .sha256 file is missing");
  }
  let manifest;
  try {
    manifest = JSON.parse(readFileSync(manifestPath, "utf8"));
  } catch {
    throw new Error("Backup manifest is not valid JSON");
  }
  if (manifest.kind !== expectedKind) {
    throw new Error(`Backup kind mismatch: expected ${expectedKind}`);
  }
  if (manifest.fileName !== basename(backupPath)) {
    throw new Error("Backup file name does not match its manifest");
  }
  const size = statSync(backupPath).size;
  if (manifest.sizeBytes !== size) {
    throw new Error("Backup size does not match its manifest");
  }
  const actualSha = await sha256File(backupPath);
  if (manifest.sha256 !== actualSha) {
    throw new Error("Backup SHA-256 does not match its manifest");
  }
  const checksumLine = readFileSync(checksumPath, "utf8").trim();
  const [checksumSha, checksumName] = checksumLine.split(/\s+/);
  if (checksumSha !== actualSha || checksumName !== basename(backupPath)) {
    throw new Error("Backup .sha256 file does not match the backup");
  }
  return { backupPath, manifestPath, checksumPath, manifest };
}

export function ensureDirFor(path) {
  mkdirSync(dirname(path), { recursive: true });
}
