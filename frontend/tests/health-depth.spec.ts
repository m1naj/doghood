import { expect, test, type Page, type Route } from "@playwright/test";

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

const OWNER_PROFILE = {
  id: "22222222-2222-4222-8222-222222222222",
  email: "health-depth-owner@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
};

const DOG_ID = "33333333-3333-4333-8333-333333333333";

const BASE_DOG = {
  id: DOG_ID,
  name: "Рекс",
  breed: "Метис",
  birthDate: "2023-04-01",
  sex: "MALE",
  notes: "Любит мяч",
  publicProfile: false,
  photo: null,
  createdAt: "2026-12-21T10:00:00Z",
  updatedAt: "2026-12-21T10:00:00Z",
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

async function mockLogin(page: Page): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "health-depth-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-30T00:00:00Z",
      profile: OWNER_PROFILE,
    });
  });
}

test("owner sees weight chart, manages allergies and opens printable vet summary", async ({
  page,
}) => {
  const events = [
    {
      id: "event-weight-old",
      dogId: DOG_ID,
      type: "WEIGHT",
      eventDate: "2026-10-01",
      notes: null,
      weightKg: 10,
      clinicName: null,
      vetName: null,
      visitReason: null,
      recommendations: null,
      costRub: null,
      vaccineName: null,
      nextDueDate: null,
      attachment: null,
      createdAt: "2026-10-01T10:00:00Z",
    },
    {
      id: "event-weight-new",
      dogId: DOG_ID,
      type: "WEIGHT",
      eventDate: "2026-12-01",
      notes: null,
      weightKg: 12,
      clinicName: null,
      vetName: null,
      visitReason: null,
      recommendations: null,
      costRub: null,
      vaccineName: null,
      nextDueDate: null,
      attachment: null,
      createdAt: "2026-12-01T10:00:00Z",
    },
    {
      id: "event-visit",
      dogId: DOG_ID,
      type: "VISIT",
      eventDate: "2026-11-15",
      notes: "Плановый осмотр",
      weightKg: null,
      clinicName: "Ветлекарь",
      vetName: "Иванов И.И.",
      visitReason: "Осмотр",
      recommendations: "Продолжить лечение",
      costRub: 1250.5,
      vaccineName: null,
      nextDueDate: null,
      attachment: null,
      createdAt: "2026-11-15T10:00:00Z",
    },
    {
      id: "event-vaccine",
      dogId: DOG_ID,
      type: "VACCINATION",
      eventDate: "2026-11-20",
      notes: "Перенёс хорошо",
      weightKg: null,
      clinicName: null,
      vetName: null,
      visitReason: null,
      recommendations: null,
      costRub: null,
      vaccineName: "Нобивак DHPPi",
      nextDueDate: "2027-11-20",
      attachment: null,
      createdAt: "2026-11-20T10:00:00Z",
    },
  ];
  const alerts: Array<{
    id: string;
    dogId: string;
    kind: string;
    title: string;
    details: string | null;
    severity: string;
    createdAt: string;
  }> = [
    {
      id: "alert-1",
      dogId: DOG_ID,
      kind: "ALLERGY",
      title: "Курица",
      details: "Отёк морды после корма",
      severity: "SEVERE",
      createdAt: "2026-11-01T10:00:00Z",
    },
  ];
  const alertsRequests: string[] = [];

  await mockLogin(page);
  await page.route("**/api/v1/dogs", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [BASE_DOG]);
  });
  await page.route(`**/api/v1/dogs/${DOG_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, BASE_DOG);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(`**/api/v1/dogs/${DOG_ID}/health-events`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, events);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(new RegExp(`/api/v1/dogs/${DOG_ID}/medical-alerts(/[^/?]+)?$`), async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    alertsRequests.push(`${route.request().method()} ${url.pathname}`);
    if (route.request().method() === "GET") {
      await json(route, 200, alerts);
      return;
    }
    if (route.request().method() === "POST") {
      const input = route.request().postDataJSON() as Record<string, unknown>;
      const created = {
        id: "alert-new",
        dogId: DOG_ID,
        kind: String(input.kind),
        title: String(input.title),
        details: input.details ? String(input.details) : null,
        severity: input.severity ? String(input.severity) : "UNKNOWN",
        createdAt: "2026-12-27T10:00:00Z",
      };
      alerts.unshift(created);
      await json(route, 201, created);
      return;
    }
    if (route.request().method() === "DELETE") {
      const id = decodeURIComponent(url.pathname.split("/").at(-1) ?? "");
      const index = alerts.findIndex((item) => item.id === id);
      if (index >= 0) alerts.splice(index, 1);
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/reminders(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [
      {
        id: "reminder-1",
        dogId: DOG_ID,
        dogName: "Рекс",
        title: "Давать лекарство",
        dueAt: "2026-12-28T06:00:00Z",
        timeZone: "Europe/Moscow",
        recurrence: "DAILY",
        category: "MEDICATION",
        details: "1 таблетка после еды",
        assigneeUserId: null,
        assigneeEmail: null,
        status: "ACTIVE",
        createdAt: "2026-12-20T10:00:00Z",
        updatedAt: "2026-12-20T10:00:00Z",
        history: [],
      },
    ]);
  });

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
  await page.getByRole("link", { name: "Собака" }).click();
  await expect(page).toHaveURL(/\/dog$/);
  await page.getByRole("link", { name: "Открыть" }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}$`));
  await page.getByRole("link", { name: "Здоровье", exact: true }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/health$`));

  // Weight chart and structured data are visible.
  await expect(page.getByRole("heading", { name: "График веса" })).toBeVisible();
  await expect(page.locator(".weight-chart__summary")).toContainText("Последний вес: 12 кг");
  await expect(page.locator(".weight-chart__summary")).toContainText("Изменение: +2 кг");
  await expect(page.getByRole("img", { name: /График веса: 2 измерений/ })).toBeVisible();
  await expect(page.getByText("Ветлекарь · Иванов И.И.")).toBeVisible();
  await expect(page.getByText(/Стоимость:/)).toContainText("1 250,50");
  await expect(page.getByText(/Следующая прививка: 20 ноября 2027/)).toBeVisible();

  // Allergy list: existing alert, create a new one, delete it.
  await expect(page.getByText("Аллергия: Курица")).toBeVisible();
  await page.getByLabel("Тип", { exact: true }).selectOption("CONTRAINDICATION");
  await page.getByLabel("Степень тяжести").selectOption("MODERATE");
  await page.getByLabel("Аллерген или ограничение").fill("  Препарат X  ");
  await page.getByLabel("Подробности (необязательно)").fill("  Не применять  ");
  await page.getByRole("button", { name: "Добавить в список" }).click();
  await expect(page.getByText("Запись добавлена в список аллергий и ограничений.")).toBeVisible();
  const newAlert = page.locator(".medical-alert-list li").filter({ hasText: "Препарат X" });
  await expect(newAlert).toContainText("Противопоказание");
  await expect(newAlert).toContainText("средняя");
  await expect(newAlert).toContainText("Не применять");
  const postRequest = alertsRequests.find((item) => item.startsWith("POST "));
  expect(postRequest).toBeDefined();
  await newAlert.getByRole("button", { name: "Удалить" }).click();
  await expect(page.locator(".medical-alert-list li").filter({ hasText: "Препарат X" })).toHaveCount(0);
  await expect(page.locator(".medical-alert-list li").filter({ hasText: "Курица" })).toBeVisible();

  // Printable vet summary uses the same data and only works as a real page.
  await page.getByRole("link", { name: "Печать / PDF для ветеринара" }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/health/print$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Карта здоровья");
  await expect(page.getByRole("button", { name: "Печать / сохранить PDF" })).toBeVisible();
  await expect(page.getByText("Курица")).toBeVisible();
  await expect(page.getByText("Отёк морды после корма")).toBeVisible();
  await expect(page.getByText("Нобивак DHPPi")).toBeVisible();
  await expect(page.getByText("Ветлекарь")).toBeVisible();
  await expect(page.getByText("Продолжить лечение")).toBeVisible();
  await expect(page.getByText("Давать лекарство")).toBeVisible();
  await expect(page.locator(".weight-chart__summary")).toContainText("Последний вес: 12 кг");
  await expect(page.getByText(/не официальная ветеринарная карта/)).toBeVisible();

  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth,
  );
  expect(overflow).toBe(false);
});
