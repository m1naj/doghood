import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P3-3 ADMIN-only launch-readiness report.
// These checks are synthetic UI fixtures, not real deployment configuration.

const CITY = {
  id: "ff927158-43a8-50eb-8d04-f3b21d98f67b",
  name: "Новосибирск",
  region: "Новосибирская область",
  countryCode: "RU",
  timeZone: "Asia/Novosibirsk",
  demo: false,
  isLaunchCity: true,
  centerLat: 55.0302,
  centerLon: 82.9204,
};

const ADMIN_PROFILE = {
  id: "readiness-admin-e2e-id",
  email: "readiness-admin-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "ADMIN",
  emailVerified: true,
};

const OWNER_PROFILE = {
  id: "readiness-owner-e2e-id",
  email: "readiness-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const LAUNCH_CITY_CHECK = {
  id: "launch-city",
  status: "PASS",
  title: "Пилотный город",
  detail: "Пилотный город: Новосибирск.",
};

const SMTP_FAIL_CHECK = {
  id: "smtp",
  status: "FAIL",
  title: "SMTP-провайдер",
  detail:
    "SPRING_MAIL_HOST должен указывать на реальный SMTP-провайдера, не localhost/Mailpit.",
};

const SMTP_PASS_CHECK = {
  id: "smtp",
  status: "PASS",
  title: "SMTP-провайдер",
  detail: "Настроены реальный SMTP-хост, авторизация и STARTTLS.",
};

const TELEGRAM_WARN_CHECK = {
  id: "telegram",
  status: "WARN",
  title: "Telegram-бот",
  detail:
    "Telegram-бот выключен: подтверждение телефона недоступно. Для пилота задайте переменные Telegram.",
};

const BLOCKED_REPORT = {
  ready: false,
  profile: "default",
  passed: 1,
  warnings: 1,
  failed: 1,
  checks: [LAUNCH_CITY_CHECK, SMTP_FAIL_CHECK, TELEGRAM_WARN_CHECK],
};

const READY_WITH_WARNING_REPORT = {
  ready: true,
  profile: "prod",
  passed: 2,
  warnings: 1,
  failed: 0,
  checks: [LAUNCH_CITY_CHECK, SMTP_PASS_CHECK, TELEGRAM_WARN_CHECK],
};

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization,content-type",
  "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
};

async function preflight(route: Route): Promise<boolean> {
  if (route.request().method() === "OPTIONS") {
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
    return true;
  }
  return false;
}

async function json(route: Route, status: number, body: unknown): Promise<void> {
  await route.fulfill({
    status,
    headers: CORS_HEADERS,
    contentType: "application/json",
    body: JSON.stringify(body),
  });
}

async function mockLogin(page: Page, profile: unknown): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      token: "readiness-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-27T00:00:00Z",
      profile,
    });
  });
}

async function signIn(page: Page, email: string, next?: string): Promise<void> {
  await page.goto(next ? `/login?next=${encodeURIComponent(next)}` : "/login");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Войти" }).click();
}

async function mockOverview(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/admin\/overview$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      pendingPublications: 0,
      overduePublications: 0,
      openReports: 0,
      submittedAppeals: 0,
      blockedUsers: 0,
      quarantinedFiles: 0,
    });
  });
}

async function mockEmptyReports(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/admin\/reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("launch readiness is ADMIN-only: guests and regular users never fetch it", async ({
  page,
}) => {
  const calls: string[] = [];

  await page.goto("/admin");
  await expect(page.getByText("Нужно войти в аккаунт")).toBeVisible();
  await expect(page.getByRole("tab", { name: "Готовность" })).toHaveCount(0);

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/admin\/launch-readiness$/, async (route) => {
    if (await preflight(route)) return;
    calls.push(route.request().method());
    await json(route, 403, { code: "forbidden", message: "Forbidden" });
  });

  await signIn(page, OWNER_PROFILE.email, "/admin");
  await expect(page).toHaveURL(/\/admin$/);
  await expect(page.getByText("Раздел только для администраторов")).toBeVisible();
  await expect(page.getByRole("tab", { name: "Готовность" })).toHaveCount(0);
  expect(calls).toHaveLength(0);
  await expectNoHorizontalOverflow(page);
});

test("admin sees blocked readiness checks, then refreshes to a ready report with a warning", async ({
  page,
}) => {
  let calls = 0;
  let allowReady = false;

  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page);
  await mockEmptyReports(page);
  await page.route(/\/api\/v1\/admin\/launch-readiness$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    calls += 1;
    await json(route, 200, allowReady ? READY_WITH_WARNING_REPORT : BLOCKED_REPORT);
  });

  await signIn(page, ADMIN_PROFILE.email, "/admin");
  await expect(page).toHaveURL(/\/admin$/);
  await page.getByRole("tab", { name: "Готовность" }).click();

  await expect(
    page.getByRole("heading", { name: "Готовность к production-запуску" }),
  ).toBeVisible();
  await expect(page.locator(".admin-readiness__intro")).toContainText(
    "без показа секретов",
  );
  const summary = page.locator(".admin-readiness__summary");
  await expect(summary).toContainText("Конфигурация не готова к запуску");
  await expect(summary).toContainText(
    "Пройдено: 1. Предупреждений: 1. Ошибок: 1.",
  );
  await expect(summary).toContainText("Активный профиль: default");
  await expect(page.locator(".admin-readiness__check--pass")).toContainText(
    "Пилотный город",
  );
  await expect(page.locator(".admin-readiness__check--fail")).toContainText(
    "SMTP-провайдер",
  );
  await expect(page.locator(".admin-readiness__check--fail")).toContainText("smtp");
  await expect(page.locator(".admin-readiness__check--warn")).toContainText(
    "Telegram-бот",
  );
  await expectNoHorizontalOverflow(page);

  allowReady = true;
  await page.getByRole("button", { name: "Обновить проверку" }).click();
  await expect(summary).toContainText("Конфигурация готова с предупреждениями");
  await expect(summary).toContainText(
    "Пройдено: 2. Предупреждений: 1. Ошибок: 0.",
  );
  await expect(summary).toContainText("Активный профиль: prod");
  await expect(page.locator(".admin-readiness__check--fail")).toHaveCount(0);
  await expect(page.locator(".admin-readiness__check--warn")).toContainText(
    "Telegram-бот",
  );
  await expect(page.locator(".admin-readiness__check--warn")).toContainText("telegram");
  await expectNoHorizontalOverflow(page);
  expect(calls).toBeGreaterThanOrEqual(2);
});

test("readiness endpoint failure shows an error state and retry recovers", async ({
  page,
}) => {
  let calls = 0;
  let allowSuccess = false;

  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page);
  await mockEmptyReports(page);
  await page.route(/\/api\/v1\/admin\/launch-readiness$/, async (route) => {
    if (await preflight(route)) return;
    calls += 1;
    if (!allowSuccess) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 200, READY_WITH_WARNING_REPORT);
  });

  await signIn(page, ADMIN_PROFILE.email, "/admin");
  await expect(page).toHaveURL(/\/admin$/);
  await page.getByRole("tab", { name: "Готовность" }).click();

  await expect(
    page.getByText("Не удалось получить отчёт о готовности"),
  ).toBeVisible();
  await expect(page.locator(".admin-readiness__summary")).toHaveCount(0);

  allowSuccess = true;
  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(page.locator(".admin-readiness__summary")).toContainText(
    "Конфигурация готова с предупреждениями",
  );
  await expect(
    page.getByRole("heading", { name: "Готовность к production-запуску" }),
  ).toBeVisible();
  expect(calls).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);
});
