import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-3 trusted publishers and phone verification.
// None of these records are shipped or seeded in the application.
const CITY = {
  id: "11111111-1111-4111-8111-111111111111",
  name: "Москва",
  region: "Москва",
  countryCode: "RU",
  timeZone: "Europe/Moscow",
  demo: false,
  centerLat: 55.751244,
  centerLon: 37.618423,
};

const BASE_PROFILE = {
  id: "trusted-e2e-user",
  email: "trusted-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
  phone: null,
  phoneVerified: false,
  trustedPublisher: false,
  trustedSource: null,
};

const TRUSTED_PROFILE = {
  ...BASE_PROFILE,
  phone: "+79991234567",
  phoneVerified: true,
  trustedPublisher: true,
  trustedSource: "PHONE_EMAIL",
};

const ADMIN_PROFILE = {
  ...BASE_PROFILE,
  id: "admin-trusted-e2e",
  email: "admin-trusted-e2e@example.com",
  role: "ADMIN",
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

async function mockLoginAndMe(page: Page, getProfile: () => unknown): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "trusted-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
      profile: getProfile(),
    });
  });
  await page.route("**/api/v1/me", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, getProfile());
  });
}

async function signIn(page: Page): Promise<void> {
  await page.goto("/login");
  await page.getByLabel("Email").fill("trusted-e2e@example.com");
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Войти" }).click();
  await expect(page).toHaveURL(/\/$/);
  const profileLink = page.getByRole("link", { name: "Профиль", exact: true });
  const profileLinkHref = await profileLink.getAttribute("href");
  if (profileLinkHref === "/profile") {
    await profileLink.click();
  } else {
    await page.getByRole("link", { name: "Настройки", exact: true }).click();
    await expect(page).toHaveURL(/\/settings$/);
    await page.getByRole("link", { name: /Аккаунт и профиль/ }).click();
  }
  await expect(page).toHaveURL(/\/profile$/);
}

async function openMainTab(page: Page, name: string): Promise<void> {
  const link = page.getByRole("link", { name: name === "Сообщество" ? /^(Сообщество|Лента)$/ : name, exact: name !== "Сообщество" });
  await link.focus();
  await page.keyboard.press("Enter");
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("profile phone verification auto-grants trusted author after email+phone", async ({
  page,
}) => {
  let currentProfile: Record<string, unknown> = { ...BASE_PROFILE };
  let startCalls = 0;
  let statusCalls = 0;

  await mockLoginAndMe(page, () => currentProfile);
  await page.route("**/api/v1/me/phone/telegram/start", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    startCalls += 1;
    if (startCalls === 1) {
      await json(route, 503, {
        code: "telegram_unavailable",
        message: "Telegram phone verification is unavailable",
      });
      return;
    }
    await json(route, 200, {
      status: "link_ready",
      botUsername: "doghood_test_bot",
      deepLink: "https://t.me/doghood_test_bot?start=test-token-123",
      expiresAt: "2026-12-24T21:30:00Z",
    });
  });
  await page.route("**/api/v1/me/phone/telegram/status", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    statusCalls += 1;
    if (statusCalls === 1) {
      await json(route, 200, {
        status: "PENDING",
        phone: null,
        phoneVerified: false,
        trustedPublisher: false,
        trustedSource: null,
        expiresAt: "2026-12-24T21:30:00Z",
        errorCode: null,
      });
      return;
    }
    currentProfile = { ...TRUSTED_PROFILE };
    await json(route, 200, {
      status: "VERIFIED",
      phone: "+79991234567",
      phoneVerified: true,
      trustedPublisher: true,
      trustedSource: "PHONE_EMAIL",
      expiresAt: null,
      errorCode: null,
    });
  });

  await signIn(page);
  await expect(page.getByRole("heading", { name: "Телефон и доверенный автор" })).toBeVisible();
  await expect(page.getByText("Обычный автор", { exact: true })).toBeVisible();
  await expect(page.getByText(/Доверенные авторы публикуют посты/)).toBeVisible();
  await expect(page.getByText(/Подтвердите номер через бесплатного Telegram-бота/)).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Temporary Telegram unavailability is shown inline and can be retried.
  await page.getByRole("button", { name: "Подтвердить через Telegram" }).click();
  await expect(
    page.getByText("Подтверждение через Telegram временно недоступно. Попробуйте позже."),
  ).toBeVisible();
  expect(startCalls).toBe(1);

  await page.getByRole("button", { name: "Подтвердить через Telegram" }).click();
  const telegramLink = page.getByRole("link", { name: "Открыть Telegram-бота" });
  await expect(telegramLink).toBeVisible();
  await expect(telegramLink).toHaveAttribute(
    "href",
    "https://t.me/doghood_test_bot?start=test-token-123",
  );
  await expect(telegramLink).toHaveAttribute("target", "_blank");
  await expect(page.getByText(/Ждём подтверждения…/)).toBeVisible();
  await expect(
    page.getByRole("button", { name: "Подтвердить через Telegram" }),
  ).toHaveCount(0);
  expect(startCalls).toBe(2);

  await expect(
    page.getByText(
      "Телефон подтверждён через Telegram. Вы стали доверенным автором — ваши публикации теперь выходят без модерации.",
    ),
  ).toBeVisible({ timeout: 7000 });
  await expect(page.getByText("Доверенный автор", { exact: true })).toBeVisible();
  await expect(page.getByText("Телефон подтверждён: +79991234567")).toBeVisible();
  await expect(
    page.getByText(/Ваши посты в сообществе, объявления о потеряшках, отзывы и места публикуются сразу/),
  ).toBeVisible();
  await expect(telegramLink).toHaveCount(0);
  expect(statusCalls).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);
});

test("admin grants trusted status manually and revokes it even with verified phone", async ({
  page,
}) => {
  const users: Array<Record<string, unknown>> = [
    {
      id: "user-manual",
      email: "manual@example.com",
      role: "USER",
      enabled: true,
      emailVerified: true,
      createdAt: "2026-12-20T09:00:00Z",
      blockedAt: null,
      blockedByEmail: null,
      blockReason: null,
      phoneVerified: false,
      trustedPublisher: false,
      trustedSource: null,
      trustedAt: null,
    },
    {
      id: "user-phone",
      email: "phone@example.com",
      role: "USER",
      enabled: true,
      emailVerified: true,
      createdAt: "2026-12-20T10:00:00Z",
      blockedAt: null,
      blockedByEmail: null,
      blockReason: null,
      phoneVerified: true,
      trustedPublisher: true,
      trustedSource: "PHONE_EMAIL",
      trustedAt: "2026-12-24T10:00:00Z",
    },
  ];
  const trustPatches: Array<{ id: string; body: unknown }> = [];

  await mockLoginAndMe(page, () => ADMIN_PROFILE);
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
  await page.route(/\/api\/v1\/admin\/reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/admin\/users(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: users, total: users.length, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/admin\/users\/[^/]+\/trust$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "PATCH") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const id = new URL(route.request().url()).pathname.split("/").at(-2) ?? "";
    const body = route.request().postDataJSON() as { trusted: boolean };
    trustPatches.push({ id, body });
    const index = users.findIndex((item) => item.id === id);
    const next = {
      ...users[index],
      trustedPublisher: body.trusted,
      trustedSource: body.trusted ? "MANUAL" : null,
      trustedAt: body.trusted ? "2026-12-24T12:00:00Z" : null,
    };
    users[index] = next;
    await json(route, 200, next);
  });

  await signIn(page);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть админ-панель" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть админ-панель" }).click();
  await expect(page).toHaveURL(/\/admin$/);
  await page.getByRole("tab", { name: "Пользователи" }).click();

  const manualCard = page.locator("article.admin-card").filter({ hasText: "manual@example.com" });
  const phoneCard = page.locator("article.admin-card").filter({ hasText: "phone@example.com" });
  await expect(manualCard).toBeVisible();
  await expect(
    manualCard.locator(".badge").filter({ hasText: "Доверенный автор" }),
  ).toHaveCount(0);
  await expect(
    manualCard.locator(".badge").filter({ hasText: "Телефон подтверждён" }),
  ).toHaveCount(0);
  await expect(
    phoneCard.locator(".badge").filter({ hasText: "Доверенный автор" }),
  ).toBeVisible();
  await expect(
    phoneCard.locator(".badge").filter({ hasText: "Телефон подтверждён" }),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page);

  await manualCard.getByRole("button", { name: "Выдать доверенного" }).click();
  await expect(page.getByText("Флаг «Доверенный автор» выдан: manual@example.com.")).toBeVisible();
  await expect(
    manualCard.locator(".badge").filter({ hasText: "Доверенный автор" }),
  ).toBeVisible();
  await expect(
    manualCard.getByRole("button", { name: "Отозвать доверенного" }),
  ).toBeVisible();
  expect(trustPatches[0]).toEqual({ id: "user-manual", body: { trusted: true } });

  // Revoking works even though the phone and email stay verified.
  await phoneCard.getByRole("button", { name: "Отозвать доверенного" }).click();
  await expect(page.getByText("Флаг «Доверенный автор» отозван: phone@example.com.")).toBeVisible();
  await expect(
    phoneCard.locator(".badge").filter({ hasText: "Доверенный автор" }),
  ).toHaveCount(0);
  await expect(
    phoneCard.locator(".badge").filter({ hasText: "Телефон подтверждён" }),
  ).toBeVisible();
  await expect(phoneCard).toContainText("Телефон подтверждёнДа");
  await expect(
    phoneCard.getByRole("button", { name: "Выдать доверенного" }),
  ).toBeVisible();
  expect(trustPatches[1]).toEqual({ id: "user-phone", body: { trusted: false } });
  await expectNoHorizontalOverflow(page);
});

test("trusted author publishes a community post immediately without moderation", async ({
  page,
}) => {
  const createdBodies: unknown[] = [];
  await mockLoginAndMe(page, () => TRUSTED_PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as { body: string };
      createdBodies.push(body);
      await json(route, 201, {
        id: "trusted-post-1",
        body: body.body,
        cityId: CITY.id,
        cityName: CITY.name,
        status: "PUBLISHED",
        createdAt: "2026-12-24T12:00:00Z",
        updatedAt: "2026-12-24T12:00:00Z",
        publishedAt: "2026-12-24T12:00:00Z",
        moderatedAt: null,
        rejectionReason: null,
        rejectionComment: null,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });

  await signIn(page);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  await page.getByRole("link", { name: "Написать пост" }).click();
  await expect(page).toHaveURL(/\/community\/new$/);
  await expect(page.getByText(/Вы доверенный автор: публикация будет привязана/)).toBeVisible();
  await page
    .getByLabel("Текст публикации")
    .fill("Доверенный автор: гуляем в парке каждый вечер.");
  await page.getByRole("button", { name: "Опубликовать" }).click();

  await expect(page.getByRole("heading", { name: "Публикация опубликована" })).toBeVisible();
  await expect(
    page.getByText("Доверенный автор: публикация сразу появилась в ленте города Москва."),
  ).toBeVisible();
  await expect(
    page.getByRole("heading", { name: "Публикация отправлена на модерацию" }),
  ).toHaveCount(0);
  expect(createdBodies).toEqual([
    { body: "Доверенный автор: гуляем в парке каждый вечер." },
  ]);
  await expectNoHorizontalOverflow(page);
});
