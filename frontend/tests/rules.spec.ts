import { expect, test } from "@playwright/test";

test("public rules page explains publication, moderation, reports and blocking", async ({
  page,
}) => {
  await page.goto("/rules");

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Правила Doghood");
  await expect(page.getByText(/версия 27\.12\.2026/)).toBeVisible();
  await expect(page.getByRole("heading", { name: "Что можно публиковать" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Что запрещено" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Потеряшки и контакты" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Модерация" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Жалобы и блокировки" })).toBeVisible();
  await expect(page.getByText(/Контакт для связи из объявления виден/)).toBeVisible();
  await expect(page.getByText(/апелляцию в личном кабинете в течение 14 дней/)).toBeVisible();
  await expect(page.getByRole("link", { name: "На главную" })).toBeVisible();

  const widths = await page.evaluate(() => ({
    scroll: document.documentElement.scrollWidth,
    client: document.documentElement.clientWidth,
  }));
  expect(widths.scroll).toBeLessThanOrEqual(widths.client + 1);
});
