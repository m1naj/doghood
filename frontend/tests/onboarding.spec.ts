import { expect, test, type Page } from "@playwright/test";

// These responses are explicit Playwright mocks for the E2E flow only.
// The application itself does not ship demo accounts or demo cities.
const CITY = {
  id: "11111111-1111-4111-8111-111111111111",
  name: "Демо-город",
  countryCode: "RU",
  timeZone: "Europe/Moscow",
  demo: true,
};

const PROFILE_BEFORE = {
  id: "22222222-2222-4222-8222-222222222222",
  email: "e2e@example.com",
  city: null,
  locale: "ru",
  onboardingCompleted: false,
};

const PROFILE_AFTER = {
  ...PROFILE_BEFORE,
  city: CITY,
  onboardingCompleted: true,
};

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization,content-type",
  "Access-Control-Allow-Methods": "GET,POST,PATCH,OPTIONS",
};

async function mockEndpoint(
  page: Page,
  path: string,
  status: number,
  body: unknown,
): Promise<void> {
  await page.route(`**${path}`, async (route) => {
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await route.fulfill({
      status,
      headers: CORS_HEADERS,
      contentType: "application/json",
      body: JSON.stringify(body),
    });
  });
}

test("registration and onboarding reach a real profile state", async ({ page }) => {
  await mockEndpoint(page, "/api/v1/auth/register", 201, {
    token: "e2e-token",
    tokenType: "Bearer",
    expiresAt: "2026-12-22T00:00:00Z",
    profile: PROFILE_BEFORE,
  });
  await mockEndpoint(page, "/api/v1/cities", 200, [CITY]);
  await mockEndpoint(page, "/api/v1/me/onboarding", 200, PROFILE_AFTER);

  await page.goto("/register");
  await page.getByLabel("Email").fill("e2e@example.com");
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Создать аккаунт" }).click();

  await expect(page).toHaveURL(/\/onboarding$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Настройка профиля");

  await page.getByLabel("Город").selectOption(CITY.id);
  await page.getByRole("button", { name: "Продолжить" }).click();

  await expect(page).toHaveURL(/\/profile$/);
  await expect(page.getByText("e2e@example.com")).toBeVisible();
  await expect(page.getByText(CITY.name)).toBeVisible();
  await expect(page.getByText("демо", { exact: true })).toBeVisible();
});

test("profile asks for login when there is no session", async ({ page }) => {
  await page.goto("/profile");

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Профиль");
  await expect(page.getByText("Войдите в аккаунт")).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти" })).toBeVisible();
});
