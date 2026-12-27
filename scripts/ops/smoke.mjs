#!/usr/bin/env node
// Post-deploy smoke checks for the Doghood API and web shell. Reads only public
// endpoints and prints status codes/check ids; never sends credentials or secrets.

const args = process.argv.slice(2);
function arg(name, fallback) {
  const index = args.indexOf(name);
  return index >= 0 && args[index + 1] ? args[index + 1] : fallback;
}

const apiBase = arg("--api", process.env.DOG_SMOKE_API_BASE_URL || "http://127.0.0.1:8080").replace(/\/+$/, "");
const webBase = arg("--web", process.env.DOG_SMOKE_WEB_BASE_URL || "http://127.0.0.1:3000").replace(/\/+$/, "");
const timeoutMs = Number(arg("--timeout-ms", process.env.DOG_SMOKE_TIMEOUT_MS || "15000"));
const cityQuery = arg("--city", process.env.DOG_SMOKE_CITY || "Новосибирск");

const checks = [];

async function request(url, options = {}) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    return await fetch(url, { ...options, signal: controller.signal, redirect: "manual" });
  } finally {
    clearTimeout(timer);
  }
}

async function check(id, fn) {
  try {
    const detail = await fn();
    checks.push({ id, ok: true, detail });
  } catch (error) {
    checks.push({ id, ok: false, detail: error instanceof Error ? error.message : String(error) });
  }
}

function expect(condition, message) {
  if (!condition) throw new Error(message);
}

await check("api-health", async () => {
  const res = await request(`${apiBase}/api/v1/health`);
  expect(res.status === 200, `expected 200, got ${res.status}`);
  const body = await res.json();
  expect(body.status === "ok" && body.service === "doghood", "unexpected health payload");
  return "200 ok";
});

await check("api-cities-launch-city", async () => {
  const url = new URL(`${apiBase}/api/v1/cities`);
  url.searchParams.set("q", cityQuery);
  url.searchParams.set("limit", "10");
  const res = await request(url);
  expect(res.status === 200, `expected 200, got ${res.status}`);
  const cities = await res.json();
  expect(Array.isArray(cities), "cities response is not an array");
  expect(cities.some((city) => city && city.isLaunchCity === true), `no launch city found for "${cityQuery}"`);
  return `${cities.length} city row(s), launch city present`;
});

await check("api-place-categories", async () => {
  const res = await request(`${apiBase}/api/v1/places/categories`);
  expect(res.status === 200, `expected 200, got ${res.status}`);
  const categories = await res.json();
  expect(Array.isArray(categories) && categories.length >= 9, "expected at least 9 place categories");
  return `${categories.length} categories`;
});

await check("api-admin-private", async () => {
  const res = await request(`${apiBase}/api/v1/admin/launch-readiness`);
  expect([401, 403].includes(res.status), `admin endpoint must not be public, got ${res.status}`);
  return `${res.status} without a session`;
});

await check("web-login-shell", async () => {
  const res = await request(`${webBase}/login`);
  expect(res.status === 200, `expected 200, got ${res.status}`);
  expect((res.headers.get("content-type") || "").includes("text/html"), "login is not HTML");
  expect(res.headers.get("x-content-type-options") === "nosniff", "missing nosniff header");
  expect((res.headers.get("x-frame-options") || "").toUpperCase() === "DENY", "missing frame-deny header");
  const html = await res.text();
  expect(html.includes("Вход") || html.includes("Doghood"), "login page content missing");
  return "200 html, security headers present";
});

await check("web-rules-shell", async () => {
  const res = await request(`${webBase}/rules`);
  expect(res.status === 200, `expected 200, got ${res.status}`);
  const html = await res.text();
  expect(html.includes("Правила Doghood"), "rules page content missing");
  return "200 html";
});

const failed = checks.filter((item) => !item.ok);
console.log(JSON.stringify({
  apiBase,
  webBase,
  passed: checks.length - failed.length,
  failed: failed.length,
  checks,
}, null, 2));

if (failed.length > 0) process.exit(1);
