import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for the design-system settings screen (P3-6):
// theme preference, change-password API states and settings navigation.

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

const OWNER_PROFILE = {
  id: "settings-owner-e2e-id",
  email: "settings-owner-e2e@example.com",
  username: "alice.dog",
  displayName: "Алиса Тестовая",
  bio: null,
  avatar: null,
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

async function json(route: Route, status: number, body?: unknown): Promise<void> {
  await route.fulfill({
    status,
    headers: CORS_HEADERS,
    ...(body === undefined ? {} : { contentType: "application/json", body: JSON.stringify(body) }),
  });
}

async function mockOwnerSession(
  page: Page,
  onMe?: (authorization: string | undefined) => void,
): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "settings-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2027-01-01T00:00:00Z",
      profile: OWNER_PROFILE,
    });
  });
  await page.route(/\/api\/v1\/me$/, async (route) => {
    if (await preflight(route)) return;
    onMe?.(route.request().headers()["authorization"]);
    await json(route, 200, OWNER_PROFILE);
  });
}

async function signIn(page: Page): Promise<void> {
  await page.goto("/login");
  await page.getByLabel("Email").fill(OWNER_PROFILE.email);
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

async function openSettingsFromProfile(page: Page): Promise<void> {
  const settingsLink = page.getByRole("link", { name: "Настройки" });
  await expect(settingsLink).toHaveAttribute("href", "/settings");
  await settingsLink.click();
  await expect(page).toHaveURL(/\/settings$/);
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth,
  );
  expect(overflow).toBe(false);
}

test("owner opens settings from the profile gear, switches themes and the choice persists", async ({
  page,
}) => {
  const meAuthHeaders: Array<string | undefined> = [];
  await mockOwnerSession(page, (authorization) => meAuthHeaders.push(authorization));
  await signIn(page);

  await expect(
    page.getByRole("heading", { level: 1, name: "Профиль" }),
  ).toBeVisible();
  await openSettingsFromProfile(page);

  await expect(
    page.getByRole("heading", { level: 1, name: "Настройки" }),
  ).toBeVisible();
  await expect(page.getByRole("heading", { name: "Оформление" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Безопасность" })).toBeVisible();
  await expect(page.getByRole("link", { name: /Уведомления/ })).toHaveAttribute(
    "href",
    "/notifications",
  );
  await expect(page.getByRole("link", { name: /Аккаунт и профиль/ })).toHaveAttribute(
    "href",
    "/profile",
  );

  const systemButton = page.getByRole("button", { name: /Системная/ });
  const lightButton = page.getByRole("button", { name: /Светлая/ });
  const darkButton = page.getByRole("button", { name: /Тёмная/ });
  await expect(systemButton).toHaveAttribute("aria-pressed", "true");

  await darkButton.click();
  await expect(darkButton).toHaveAttribute("aria-pressed", "true");
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
  await expect
    .poll(() => page.evaluate(() => localStorage.getItem("doghood-theme")))
    .toBe("dark");
  const darkBg = await page.evaluate(() =>
    getComputedStyle(document.documentElement).getPropertyValue("--color-bg").trim(),
  );
  expect(darkBg.toLowerCase()).toBe("#0b100e");
  await expectNoHorizontalOverflow(page);

  await lightButton.click();
  await expect(lightButton).toHaveAttribute("aria-pressed", "true");
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light");
  await expect
    .poll(() => page.evaluate(() => localStorage.getItem("doghood-theme")))
    .toBe("light");

  // A reload keeps both the selected light theme and the signed-in session
  // (sessionStorage token revalidated via GET /api/v1/me).
  await page.reload();
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light");
  await expect(page.getByRole("button", { name: /Светлая/ })).toHaveAttribute(
    "aria-pressed",
    "true",
  );
  await expect(page.getByRole("heading", { level: 1, name: "Настройки" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Изменить пароль" })).toBeVisible();
  await expect(
    page.getByText("Войдите в аккаунт, чтобы сменить пароль."),
  ).toHaveCount(0);
  expect(meAuthHeaders).toContain("Bearer settings-e2e-token");
  await expectNoHorizontalOverflow(page);
});

test("owner changes password with client validation, server error and success states", async ({
  page,
}) => {
  const requests: Array<{ currentPassword: string; newPassword: string }> = [];

  await mockOwnerSession(page);
  await page.route("**/api/v1/me/password", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "PATCH") {
      await json(route, 405, { code: "method_not_allowed" });
      return;
    }
    requests.push(route.request().postDataJSON());
    if (requests.length === 1) {
      await json(route, 403, { code: "invalid_password", message: "Current password is incorrect" });
      return;
    }
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await signIn(page);
  await openSettingsFromProfile(page);

  const current = page.getByLabel("Текущий пароль");
  const next = page.getByLabel("Новый пароль", { exact: true });
  const confirm = page.getByLabel("Повторите новый пароль");
  const submit = page.getByRole("button", { name: "Изменить пароль" });

  // Client validation catches empty, short, unchanged and mismatched passwords.
  await submit.click();
  await expect(page.getByText("Введите текущий пароль.")).toBeVisible();
  await current.fill("Sup3rSecret!");
  await next.fill("short");
  await confirm.fill("short");
  await submit.click();
  await expect(page.getByText("Новый пароль должен содержать минимум 8 символов.")).toBeVisible();
  await next.fill("Sup3rSecret!");
  await confirm.fill("Sup3rSecret!");
  await submit.click();
  await expect(page.getByText("Новый пароль должен отличаться от текущего.")).toBeVisible();
  await next.fill("N3wSecretPass!");
  await confirm.fill("N3wSecretPass-different");
  await submit.click();
  await expect(page.getByText("Пароли не совпадают. Повторите новый пароль.")).toBeVisible();
  expect(requests).toHaveLength(0);

  await confirm.fill("N3wSecretPass!");
  await submit.click();
  await expect(page.getByText("Неверный пароль. Введите текущий пароль аккаунта.")).toBeVisible();
  expect(requests).toEqual([
    { currentPassword: "Sup3rSecret!", newPassword: "N3wSecretPass!" },
  ]);

  await submit.click();
  await expect(page.getByText("Пароль изменён. Другие сеансы завершены.")).toBeVisible();
  await expect(current).toHaveValue("");
  await expect(next).toHaveValue("");
  await expect(confirm).toHaveValue("");
  expect(requests).toHaveLength(2);
  await expectNoHorizontalOverflow(page);
});
