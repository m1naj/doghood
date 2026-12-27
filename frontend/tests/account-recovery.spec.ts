import { expect, test, type Route } from "@playwright/test";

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

test("forgot-password flow is generic, validates email and shows the accepted state", async ({
  page,
}) => {
  const bodies: Array<Record<string, unknown>> = [];
  let limitNext = false;
  await page.route("**/api/v1/auth/forgot-password", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    bodies.push(route.request().postDataJSON() as Record<string, unknown>);
    if (limitNext) {
      await json(route, 429, {
        code: "rate_limited",
        message: "Слишком много попыток. Попробуйте позже.",
      });
      return;
    }
    await json(route, 202, { status: "accepted" });
  });

  await page.goto("/login");
  await page.getByRole("link", { name: "Забыли пароль?" }).click();
  await expect(page).toHaveURL(/\/forgot-password$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Восстановление пароля");

  await page.getByLabel("Email").fill("owner@example.com");
  await page.getByRole("button", { name: "Отправить ссылку" }).click();

  await expect(
    page.getByText(/Если аккаунт с таким email существует и email подтверждён/),
  ).toBeVisible();
  expect(bodies).toEqual([{ email: "owner@example.com" }]);
  await expect(page.getByRole("link", { name: "Вернуться ко входу" }).first()).toBeVisible();

  // Server errors are rendered from the API error envelope.
  limitNext = true;
  await page.goto("/forgot-password");
  await page.getByLabel("Email").fill("second@example.com");
  await page.getByRole("button", { name: "Отправить ссылку" }).click();
  await expect(page.locator(".auth-card .form-error")).toContainText("Слишком много запросов");
});

test("reset-password validates confirmation, handles invalid links and shows success", async ({
  page,
}) => {
  let rejectNext = true;
  const bodies: Array<Record<string, unknown>> = [];
  await page.route("**/api/v1/auth/reset-password", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    bodies.push(route.request().postDataJSON() as Record<string, unknown>);
    if (rejectNext) {
      rejectNext = false;
      await json(route, 400, {
        code: "invalid_password_reset_token",
        message: "Password reset link is invalid or expired",
      });
      return;
    }
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await page.goto("/reset-password?token=reset-token");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Новый пароль");

  await page.locator("#reset-new-password").fill("NewSecret!1");
  await page.locator("#reset-confirm-password").fill("Different!1");
  await page.getByRole("button", { name: "Сохранить новый пароль" }).click();
  await expect(page.locator(".auth-card .form-error")).toContainText("Пароли не совпадают");

  await page.locator("#reset-confirm-password").fill("NewSecret!1");
  await page.getByRole("button", { name: "Сохранить новый пароль" }).click();
  await expect(page.locator(".auth-card .form-error")).toContainText(
    "Ссылка для восстановления недействительна или истекла",
  );
  expect(bodies).toEqual([{ token: "reset-token", newPassword: "NewSecret!1" }]);

  await page.getByRole("button", { name: "Сохранить новый пароль" }).click();
  await expect(page.locator(".auth-card .success-note")).toContainText("Пароль изменён");
  await expect(page.getByRole("link", { name: "Войти" })).toBeVisible();
  expect(bodies).toHaveLength(2);

  // A link without a token is rejected client-side with a route back to the request form.
  await page.goto("/reset-password");
  await expect(page.getByText("Ссылка неполная")).toBeVisible();
  await expect(page.getByRole("link", { name: "Запросить ссылку" })).toHaveAttribute(
    "href",
    "/forgot-password",
  );
});
