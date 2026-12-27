import { expect, test, type Page } from "@playwright/test";

const OWNER_PROFILE = {
  id: "22222222-2222-4222-8222-222222222222",
  email: "dog-owner-e2e@example.com",
  city: {
    id: "11111111-1111-4111-8111-111111111111",
    name: "Москва",
    region: "Москва",
    countryCode: "RU",
    timeZone: "Europe/Moscow",
    demo: false,
    centerLat: 55.751244,
    centerLon: 37.618423,
  },
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
};

const DOG = {
  id: "33333333-3333-4333-8333-333333333333",
  name: "Рекс",
  breed: "Метис",
  birthDate: "2023-04-01",
  sex: "MALE",
  notes: "Любит мяч",
  createdAt: "2026-12-21T10:00:00Z",
  updatedAt: "2026-12-21T10:00:00Z",
};

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization,content-type",
  "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
};

async function mockJson(
  page: Page,
  path: string,
  method: "GET" | "POST" | "PUT" | "PATCH" | "DELETE",
  status: number,
  body: unknown,
): Promise<void> {
  await page.route(path, async (route) => {
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }

    if (route.request().method() !== method) {
      await route.fulfill({ status: 405, headers: CORS_HEADERS });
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

async function mockDogsCollection(page: Page): Promise<void> {
  await page.route("**/api/v1/dogs", async (route) => {
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }

    if (route.request().method() === "GET") {
      await route.fulfill({
        status: 200,
        headers: CORS_HEADERS,
        contentType: "application/json",
        body: JSON.stringify([]),
      });
      return;
    }

    if (route.request().method() === "POST") {
      await route.fulfill({
        status: 201,
        headers: CORS_HEADERS,
        contentType: "application/json",
        body: JSON.stringify(DOG),
      });
      return;
    }

    await route.fulfill({ status: 405, headers: CORS_HEADERS });
  });
}

test("owner creates a dog profile and sees it", async ({ page }) => {
  await mockJson(page, "**/api/v1/auth/register", "POST", 201, {
    email: "dog-owner-e2e@example.com",
    verificationSent: true,
  });
  await mockJson(page, "**/api/v1/auth/verify-email", "POST", 200, {
    token: "dog-e2e-token",
    tokenType: "Bearer",
    expiresAt: "2026-12-22T00:00:00Z",
    profile: OWNER_PROFILE,
  });
  await mockDogsCollection(page);
  await mockJson(page, "**/api/v1/dogs/*", "GET", 200, DOG);

  await page.goto("/register");
  await page.getByLabel("Email").fill("dog-owner-e2e@example.com");
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Создать аккаунт" }).click();

  // Registration only leads to the email confirmation step; the emailed link signs in.
  await expect(page).toHaveURL(/\/verify-email\?email=dog-owner-e2e%40example\.com&sent=1$/);
  await page.goto("/verify-email?token=dog-verify-token");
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
  await page.getByRole("link", { name: "Собака" }).click();

  await expect(page).toHaveURL(/\/dog$/);
  await expect(page.getByText("Профилей собаки пока нет")).toBeVisible();

  await page.getByRole("link", { name: "Добавить собаку" }).click();
  await expect(page).toHaveURL(/\/dog\/new$/);

  await page.getByLabel("Имя").fill("Рекс");
  await page.getByLabel("Порода или метис").fill("Метис");
  await page.getByLabel("Дата рождения").fill("2023-04-01");
  await page.getByLabel("Пол").selectOption("MALE");
  await page.getByLabel("Заметки о поведении").fill("Любит мяч");
  await page.getByRole("button", { name: "Добавить собаку" }).click();

  await expect(page).toHaveURL(new RegExp(`/dog/${DOG.id}$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Рекс");
  await expect(page.locator(".dog-summary__meta")).toContainText("Метис");
  await expect(page.locator(".dog-summary__notes")).toContainText("Любит мяч");
});

test("dog page asks for login when there is no session", async ({ page }) => {
  await page.goto("/dog");

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Моя собака");
  await expect(page.getByText("Войдите в аккаунт")).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти" })).toBeVisible();
});
