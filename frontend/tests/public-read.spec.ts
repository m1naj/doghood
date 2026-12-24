import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P0-5 public read flows. No shipped data.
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

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization,content-type",
  "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
};

const PUBLIC_POST = {
  id: "public-post-1",
  body: "Публичная публикация сообщества: утренняя прогулка с собакой у пруда.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "PUBLISHED",
  createdAt: "2026-12-20T09:00:00Z",
  updatedAt: "2026-12-20T10:00:00Z",
  publishedAt: "2026-12-20T10:00:00Z",
  moderatedAt: "2026-12-20T10:00:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const PUBLIC_REPORT = {
  id: "public-lost-1",
  reportType: "LOST",
  status: "ACTIVE",
  petName: "Рекс",
  description: "Потерялся пёс около парка, очень ласковый и контактный.",
  approximateArea: "Район парка",
  approxLat: 55.12,
  approxLon: 37.65,
  cityId: CITY.id,
  cityName: "Москва",
  dog: null,
  createdAt: "2026-12-21T09:00:00Z",
  updatedAt: "2026-12-21T10:00:00Z",
  publishedAt: "2026-12-21T10:00:00Z",
  expiresAt: "2027-01-20T10:00:00Z",
  closedAt: null,
  moderatedAt: "2026-12-21T10:00:00Z",
  rejectionReason: null,
  rejectionComment: null,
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

async function mockCities(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [CITY]);
  });
}

async function selectMoscow(page: Page): Promise<void> {
  await page.getByRole("button", { name: "Москва", exact: true }).click();
  await expect(page.getByText("Выбран город: Москва.")).toBeVisible();
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("guest chooses a city and reads public community and lost-pet feeds without write controls", async ({
  page,
}) => {
  await mockCities(page);
  const communityRequests: URL[] = [];
  const lostPetRequests: URL[] = [];

  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    communityRequests.push(new URL(route.request().url()));
    await json(route, 200, { items: [PUBLIC_POST], total: 1, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    lostPetRequests.push(new URL(route.request().url()));
    await json(route, 200, { items: [PUBLIC_REPORT], total: 1, limit: 10, offset: 0 });
  });

  await page.goto("/community");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Сообщество");
  await expect(page.getByRole("heading", { name: "Город ленты" })).toBeVisible();
  await selectMoscow(page);
  await expect(page.getByText(PUBLIC_POST.body)).toBeVisible();
  await expect(page.getByText("Опубликовано постов: 1. Показано: 1.")).toBeVisible();
  expect(communityRequests).toHaveLength(1);
  expect(communityRequests[0].searchParams.get("cityId")).toBe(CITY.id);
  await expect(page.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);
  await expect(page.getByRole("heading", { name: "Мои публикации" })).toHaveCount(0);
  await expect(page.getByRole("link", { name: "Войти, чтобы написать" })).toHaveAttribute(
    "href",
    "/login",
  );
  await expectNoHorizontalOverflow(page);

  await page.goto("/lost-pets");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Потеряшки");
  await expect(page.getByRole("heading", { name: "Город объявлений" })).toBeVisible();
  await selectMoscow(page);
  await expect(page.locator(".lost-pet-card__title")).toHaveText("Рекс");
  await expect(page.getByText("Найдено объявлений: 1. Показано: 1.")).toBeVisible();
  await expect(page.getByText(PUBLIC_REPORT.description)).toBeVisible();
  expect(lostPetRequests).toHaveLength(1);
  expect(lostPetRequests[0].searchParams.get("cityId")).toBe(CITY.id);
  await expect(page.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);
  await expect(page.getByRole("heading", { name: "Мои объявления" })).toHaveCount(0);
  await expect(page.getByRole("link", { name: "Войти, чтобы подать" })).toHaveAttribute(
    "href",
    "/login",
  );
  await expectNoHorizontalOverflow(page);
});

test("guest sees a localized rate-limit error on a public feed and can retry", async ({ page }) => {
  await mockCities(page);
  let attempts = 0;
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    attempts += 1;
    if (attempts === 1) {
      await route.fulfill({
        status: 429,
        headers: { ...CORS_HEADERS, "Retry-After": "30" },
        contentType: "application/json",
        body: JSON.stringify({ code: "rate_limited", message: "Too many requests" }),
      });
      return;
    }
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });

  await page.goto("/community");
  await selectMoscow(page);
  await expect(
    page.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(page.getByText("В ленте пока нет публикаций")).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти и написать пост" })).toHaveAttribute(
    "href",
    "/login",
  );
  expect(attempts).toBe(2);
});

test("public dog card loads for a guest and a hidden card looks unavailable", async ({ page }) => {
  await page.route("**/api/v1/public/dogs/dog-public-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      id: "dog-public-1",
      name: "Карди",
      breed: "Корги",
      sex: "MALE",
      ageMonths: 27,
      photo: null,
    });
  });
  await page.route("**/api/v1/public/dogs/dog-hidden", async (route) => {
    if (await preflight(route)) return;
    await json(route, 404, { code: "dog_not_found", message: "Dog profile not found" });
  });

  await page.goto("/dogs/dog-public-1");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Карди");
  await expect(page.locator(".public-dog-card__meta")).toContainText("Корги");
  await expect(page.locator(".public-dog-card__meta")).toContainText("Мальчик");
  await expect(
    page.getByText(/Владелец открыл эту карточку публично/),
  ).toBeVisible();
  await expect(page.getByText("Нужно войти в аккаунт")).toHaveCount(0);
  await expectNoHorizontalOverflow(page);

  await page.goto("/dogs/dog-hidden");
  await expect(page.getByRole("heading", { name: "Карточка недоступна" })).toBeVisible();
  await expect(page.getByText("Профиль собаки не найден")).toBeVisible();
  await expect(page.getByRole("link", { name: "На главную" })).toHaveAttribute("href", "/");
});
