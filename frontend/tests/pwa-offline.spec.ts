import { expect, test } from "@playwright/test";

test("offline fallback page explains network loss and offers retry/home actions", async ({
  page,
}) => {
  await page.goto("/offline");

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Нет соединения");
  await expect(page.getByRole("heading", { name: "Интернет сейчас недоступен" })).toBeVisible();
  await expect(page.getByText(/не показываем устаревшие данные/)).toBeVisible();
  await expect(page.getByRole("button", { name: "Повторить" })).toBeVisible();
  await expect(page.getByRole("link", { name: "На главную" })).toHaveAttribute("href", "/");
});

test("login shows a network error banner when the API is unreachable", async ({ page }) => {
  await page.route("**/api/v1/auth/login", async (route) => {
    await route.abort("failed");
  });
  await page.goto("/login");
  await page.getByLabel("Email").fill("owner@example.com");
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Войти" }).click();
  await expect(page.locator(".auth-card .form-error")).toContainText(
    "Не удалось связаться с сервером",
  );
});
