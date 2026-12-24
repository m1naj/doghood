import { expect, test } from "@playwright/test";

test("app shell works on mobile and desktop", async ({ page }) => {
  await page.route("**/api/v1/places/categories", async (route) => {
    await route.fulfill({
      status: 200,
      headers: { "Access-Control-Allow-Origin": "*" },
      contentType: "application/json",
      body: "[]",
    });
  });
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    await route.fulfill({
      status: 200,
      headers: { "Access-Control-Allow-Origin": "*" },
      contentType: "application/json",
      body: "[]",
    });
  });

  await page.goto("/");

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Добрый день");
  await expect(page.getByRole("navigation", { name: "Основная навигация" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Карта" })).toBeVisible();
  await expect(page.getByText("Напоминаний пока нет")).toBeVisible();

  const viewportWidth = page.viewportSize()?.width ?? 0;
  const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
  expect(scrollWidth).toBeLessThanOrEqual(viewportWidth);

  await page.getByRole("link", { name: "Карта" }).click();
  await expect(page).toHaveURL(/\/map$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Карта");
  await expect(page.getByRole("heading", { name: "Город для поиска" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Карта" })).toHaveAttribute("aria-current", "page");
});
