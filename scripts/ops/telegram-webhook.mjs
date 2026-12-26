#!/usr/bin/env node
// Telegram bot webhook setup/diagnostics for phone verification.
// Reads DOG_TELEGRAM_BOT_TOKEN / DOG_TELEGRAM_WEBHOOK_SECRET from the process
// environment or the repository .env file. Never prints the token or secret.
//
// Usage (run from the repo root):
//   node scripts/ops/telegram-webhook.mjs info
//   node scripts/ops/telegram-webhook.mjs set --url https://<public-host>/api/v1/telegram/webhook [--drop-pending]
//   node scripts/ops/telegram-webhook.mjs delete [--drop-pending]

import { existsSync, readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), "../..");

function parseEnvFile(path) {
  const values = {};
  if (!existsSync(path)) return values;
  for (const line of readFileSync(path, "utf8").split(/\r?\n/)) {
    const match = line.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$/);
    if (!match) continue;
    values[match[1]] = match[2].replace(/^["']|["']$/g, "");
  }
  return values;
}

function parseArgs(argv) {
  const args = { _: [] };
  for (let i = 0; i < argv.length; i += 1) {
    const token = argv[i];
    if (token === "--url") {
      args.url = argv[i + 1];
      i += 1;
    } else if (token === "--drop-pending") {
      args.dropPending = true;
    } else {
      args._.push(token);
    }
  }
  return args;
}

const fileEnv = parseEnvFile(join(ROOT, ".env"));
const envValue = (key) => (process.env[key] ?? fileEnv[key] ?? "").trim();
const token = envValue("DOG_TELEGRAM_BOT_TOKEN");
const secret = envValue("DOG_TELEGRAM_WEBHOOK_SECRET");
const apiBase = (envValue("DOG_TELEGRAM_API_BASE_URL") || "https://api.telegram.org").replace(/\/+$/, "");
const args = parseArgs(process.argv.slice(2));
const command = args._[0] ?? "info";

async function call(method, payload) {
  const response = await fetch(`${apiBase}/bot${token}/${method}`, {
    method: payload ? "POST" : "GET",
    headers: payload ? { "Content-Type": "application/json" } : undefined,
    body: payload ? JSON.stringify(payload) : undefined,
    signal: AbortSignal.timeout(15_000),
  });
  const body = await response.json().catch(() => null);
  return { status: response.status, ok: Boolean(body?.ok), result: body?.result, description: body?.description };
}

function safeWebhookInfo(info) {
  if (!info) return null;
  let url = null;
  if (info.url) {
    try {
      const parsed = new URL(info.url);
      url = `${parsed.protocol}//${parsed.host}${parsed.pathname}`;
    } catch {
      url = "invalid-url";
    }
  }
  return {
    url,
    pending_update_count: info.pending_update_count ?? 0,
    last_error_date: info.last_error_date ?? null,
    last_error_message: info.last_error_message ?? null,
    max_connections: info.max_connections ?? null,
    allowed_updates: info.allowed_updates ?? null,
  };
}

async function printInfo() {
  const info = await call("getWebhookInfo");
  if (!info.ok) {
    console.log(JSON.stringify({ step: "getWebhookInfo", ok: false, httpStatus: info.status, description: info.description }));
    return info;
  }
  console.log(JSON.stringify({ step: "getWebhookInfo", ok: true, webhook: safeWebhookInfo(info.result) }, null, 2));
  return info;
}

async function main() {
  if (!token) {
    throw new Error("DOG_TELEGRAM_BOT_TOKEN is not configured");
  }
  if (command === "info") {
    await printInfo();
    return;
  }
  if (command === "set") {
    if (!args.url || !/^https:\/\//.test(args.url)) {
      throw new Error("set requires --url https://<public-host>/api/v1/telegram/webhook");
    }
    if (!secret) {
      throw new Error("DOG_TELEGRAM_WEBHOOK_SECRET is not configured");
    }
    const result = await call("setWebhook", {
      url: args.url,
      secret_token: secret,
      allowed_updates: ["message"],
      ...(args.dropPending ? { drop_pending_updates: true } : {}),
    });
    console.log(JSON.stringify({ step: "setWebhook", ok: result.ok, httpStatus: result.status, description: result.description }));
    if (!result.ok) process.exitCode = 1;
    await printInfo();
    return;
  }
  if (command === "delete") {
    const result = await call("deleteWebhook", args.dropPending ? { drop_pending_updates: true } : {});
    console.log(JSON.stringify({ step: "deleteWebhook", ok: result.ok, httpStatus: result.status, description: result.description }));
    if (!result.ok) process.exitCode = 1;
    return;
  }
  throw new Error(`Unknown command: ${command}`);
}

main().catch((error) => {
  console.error(JSON.stringify({ ok: false, error: String(error.message || error) }));
  process.exitCode = 1;
});
