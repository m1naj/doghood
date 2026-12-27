import { readFileSync } from "node:fs";
import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for the P0-4 profile data export and account deletion.
const PROFILE = {
  id: "22222222-2222-4222-8222-222222222222",
  email: "e2e@example.com",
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
  emailVerified: true,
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

test("owner exports data with retry and deletes the account only after password and phrase confirmation", async ({
  page,
}) => {
  const exportAuthHeaders: Array<string | undefined> = [];
  const deleteBodies: unknown[] = [];
  const deleteAuthHeaders: Array<string | undefined> = [];
  let exportAttempts = 0;
  let deleteAttempts = 0;

  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "e2e-token",
      tokenType: "Bearer",
      expiresAt: "2099-12-23T00:00:00Z",
      profile: PROFILE,
    });
  });

  await page.route("**/api/v1/me/export", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    exportAuthHeaders.push(route.request().headers()["authorization"]);
    exportAttempts += 1;
    if (exportAttempts === 1) {
      await json(route, 503, { code: "internal_error", message: "Service unavailable" });
      return;
    }
    await route.fulfill({
      status: 200,
      headers: {
        ...CORS_HEADERS,
        "Access-Control-Expose-Headers": "Content-Disposition",
        "Content-Disposition": 'attachment; filename="doghood-export-2026-12-23.json"',
        "Content-Type": "application/json",
        "Cache-Control": "no-store",
      },
      body: JSON.stringify({
        exportVersion: 1,
        account: { email: PROFILE.email },
        dogs: [{ name: "Тестовый пёс" }],
      }),
    });
  });

  await page.route("**/api/v1/me/delete", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    deleteAuthHeaders.push(route.request().headers()["authorization"]);
    const body = route.request().postDataJSON() as { password: string; confirmation: string };
    deleteBodies.push(body);
    deleteAttempts += 1;
    if (deleteAttempts === 1) {
      await json(route, 403, { code: "invalid_password", message: "Password confirmation failed" });
      return;
    }
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await page.goto("/login");
  await page.getByLabel("Email").fill("e2e@example.com");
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
  await expect(page.getByRole("heading", { name: "Экспорт данных" })).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Export: failure shows an error and keeps the button usable for a retry.
  await page.getByRole("button", { name: "Скачать мои данные" }).click();
  await expect(
    page.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: "Скачать мои данные" })).toBeEnabled();

  // Export retry downloads the JSON file and reports success.
  const downloadPromise = page.waitForEvent("download");
  await page.getByRole("button", { name: "Скачать мои данные" }).click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toBe("doghood-export-2026-12-23.json");
  const downloadedPath = await download.path();
  expect(downloadedPath).not.toBeNull();
  const exported = JSON.parse(readFileSync(downloadedPath as string, "utf8")) as {
    exportVersion: number;
    account: { email: string };
  };
  expect(exported.exportVersion).toBe(1);
  expect(exported.account.email).toBe("e2e@example.com");
  await expect(
    page.getByText(
      "Файл doghood-export-2026-12-23.json сохранён в загрузки. Ссылки на вложения внутри него действуют 1 час.",
    ),
  ).toBeVisible();
  expect(exportAuthHeaders).toEqual(["Bearer e2e-token", "Bearer e2e-token"]);

  // Danger zone: nothing is sent until password and exact confirmation are provided.
  await page.getByRole("button", { name: "Удалить аккаунт", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Удаление аккаунта" }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Удалить аккаунт навсегда" }).click();
  await expect(page.getByText("Введите текущий пароль аккаунта.")).toBeVisible();
  expect(deleteBodies).toHaveLength(0);

  await page.getByLabel("Текущий пароль").fill("Sup3rSecret!");
  await page.getByLabel("Для подтверждения введите слово УДАЛИТЬ").fill("удалить");
  await page.getByRole("button", { name: "Удалить аккаунт навсегда" }).click();
  await expect(
    page.getByText("Для подтверждения введите слово УДАЛИТЬ заглавными буквами."),
  ).toBeVisible();
  expect(deleteBodies).toHaveLength(0);

  // Server rejects the password on the first attempt; the form stays open with the error.
  await page.getByLabel("Для подтверждения введите слово УДАЛИТЬ").fill("УДАЛИТЬ");
  await page.getByRole("button", { name: "Удалить аккаунт навсегда" }).click();
  await expect(
    page.getByText("Неверный пароль. Введите текущий пароль аккаунта."),
  ).toBeVisible();
  expect(deleteBodies).toEqual([
    { password: "Sup3rSecret!", confirmation: "УДАЛИТЬ" },
  ]);
  await expect(page.getByRole("heading", { name: "Удаление аккаунта" })).toBeVisible();

  // Cancel closes the form and clears sensitive fields.
  await page.getByRole("button", { name: "Отмена" }).click();
  await expect(page.getByLabel("Текущий пароль")).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Удалить аккаунт", exact: true })).toBeVisible();

  // Reopen and confirm successfully -> in-memory session is cleared and the deletion screen is shown.
  await page.getByRole("button", { name: "Удалить аккаунт", exact: true }).click();
  await expect(page.getByLabel("Текущий пароль")).toHaveValue("");
  await page.getByLabel("Текущий пароль").fill("Sup3rSecret!");
  await page.getByLabel("Для подтверждения введите слово УДАЛИТЬ").fill("УДАЛИТЬ");
  await page.getByRole("button", { name: "Удалить аккаунт навсегда" }).click();
  await expect(page.getByText("Аккаунт удалён")).toBeVisible();
  await expect(
    page.getByText(/Профиль, собаки, файлы, записи и публикации удалены/),
  ).toBeVisible();
  await expect(page.getByRole("link", { name: "Создать новый аккаунт" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Скачать мои данные" })).toHaveCount(0);
  expect(deleteBodies).toEqual([
    { password: "Sup3rSecret!", confirmation: "УДАЛИТЬ" },
    { password: "Sup3rSecret!", confirmation: "УДАЛИТЬ" },
  ]);
  expect(deleteAuthHeaders).toEqual(["Bearer e2e-token", "Bearer e2e-token"]);
  await expectNoHorizontalOverflow(page);
});

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}
