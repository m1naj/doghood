import { expect, test } from "@playwright/test";

// Explicit mocks for P3-1 pilot city surface. Not seeded data.
const NOVOSIBIRSK = {
  id: "ff927158-43a8-50eb-8d04-f3b21d98f67b",
  name: "Новосибирск",
  region: "Новосибирская обл.",
  countryCode: "RU",
  timeZone: "Asia/Novosibirsk",
  demo: false,
  isLaunchCity: true,
  centerLat: 55.008352,
  centerLon: 82.935733,
};

const OMSK = {
  id: "8ca09de1-8b1c-53c8-aa36-c3cd8b2fa710",
  name: "Омск",
  region: "Омская обл.",
  countryCode: "RU",
  timeZone: "Asia/Omsk",
  demo: false,
  isLaunchCity: false,
  centerLat: 54.98848,
  centerLon: 73.324236,
};

test("guest city chooser labels Novosibirsk as the pilot launch city", async ({ page }) => {
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (route.request().method() === "OPTIONS") {
      await route.fulfill({ status: 204, headers: { "Access-Control-Allow-Origin": "*" } });
      return;
    }
    await route.fulfill({
      status: 200,
      headers: { "Access-Control-Allow-Origin": "*" },
      contentType: "application/json",
      body: JSON.stringify([NOVOSIBIRSK, OMSK]),
    });
  });

  await page.goto("/dogs");
  const novaButton = page.getByRole("button", { name: /Новосибирск/ });
  await expect(novaButton).toBeVisible();
  await expect(novaButton.getByText("Пилотный город")).toBeVisible();
  await expect(page.getByRole("button", { name: /Омск/ }).getByText("Пилотный город")).toHaveCount(0);
  await expect(page.getByText("Города", { exact: true })).toBeVisible();
  await expect(
    page.getByText("Новосибирск — пилотный город Doghood; остальные города пока тестовые."),
  ).toBeVisible();

  await novaButton.click();
  await expect(page.getByText("Выбран город: Новосибирск (Новосибирская обл.).")).toBeVisible();
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth,
  );
  expect(overflow).toBe(false);
});
