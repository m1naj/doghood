import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for places UI checks. They are not shipped data.
// The one non-demo card ("Тестовая карточка (мок)") exists only to exercise the
// verified-moderation presentation, which no real seeded place claims yet.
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
  email: "places-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
};

const CATEGORIES = [
  { id: "c0000000-0000-4000-8000-000000000001", slug: "park", name: "Парки" },
  { id: "c0000000-0000-4000-8000-000000000002", slug: "dog_area", name: "Площадки для выгула" },
  { id: "c0000000-0000-4000-8000-000000000003", slug: "cafe", name: "Кафе и рестораны" },
  { id: "c0000000-0000-4000-8000-000000000006", slug: "clinic", name: "Ветеринарные клиники" },
];

const PARK_ID = "d0000000-0000-4000-8000-000000000001";
const CAFE_ID = "d0000000-0000-4000-8000-000000000003";
const MOCK_VERIFIED_ID = "e0000000-0000-4000-8000-000000000001";

const PARKS = { id: CATEGORIES[0].id, slug: "park", name: "Парки" };
const CAFES = { id: CATEGORIES[2].id, slug: "cafe", name: "Кафе и рестораны" };
const CLINICS = { id: CATEGORIES[3].id, slug: "clinic", name: "Ветеринарные клиники" };

const DEMO_PARK_ATTRIBUTES = [
  { key: "DOGS_ALLOWED", value: "YES", source: "DEMO_FIXTURE", updatedAt: "2026-12-22T10:00:00Z" },
  { key: "OFF_LEASH", value: "DESIGNATED_AREA", source: "DEMO_FIXTURE", updatedAt: "2026-12-22T10:00:00Z" },
  { key: "WATER_BOWL", value: "YES", source: "DEMO_FIXTURE", updatedAt: "2026-12-22T10:00:00Z" },
  { key: "ENTRY_FEE", value: "FREE", source: "DEMO_FIXTURE", updatedAt: "2026-12-22T10:00:00Z" },
  { key: "MUZZLE_REQUIRED", value: "NO", source: "DEMO_FIXTURE", updatedAt: "2026-12-22T10:00:00Z" },
];

const DEMO_PARK = {
  id: PARK_ID,
  category: PARKS,
  name: "Демо-парк «Зелёная аллея»",
  address: "Демо-адрес: Зелёная аллея, 1",
  lat: 55.7536,
  lon: 37.6215,
  distanceMeters: 340,
  verificationStatus: "USER_SUBMITTED",
  demo: true,
  lastVerifiedAt: null,
  attributes: DEMO_PARK_ATTRIBUTES,
};

const DEMO_CAFE = {
  id: CAFE_ID,
  category: CAFES,
  name: "Демо-кафе «Тёплая лапа»",
  address: "Демо-адрес: Кафельный переулок, 3",
  lat: 55.7552,
  lon: 37.6108,
  distanceMeters: 1280,
  verificationStatus: "USER_SUBMITTED",
  demo: true,
  lastVerifiedAt: null,
  attributes: [
    { key: "DOGS_ALLOWED", value: "YES", source: "DEMO_FIXTURE", updatedAt: "2026-12-22T10:00:00Z" },
    { key: "TERRACE_ALLOWED", value: "YES", source: "DEMO_FIXTURE", updatedAt: "2026-12-22T10:00:00Z" },
  ],
};

const MOCK_VERIFIED = {
  id: MOCK_VERIFIED_ID,
  category: CLINICS,
  name: "Тестовая карточка (мок)",
  address: "Тестовый адрес (мок), 1",
  lat: 55.7600,
  lon: 37.6300,
  distanceMeters: 2400,
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-01T10:00:00Z",
  attributes: [
    { key: "DOGS_ALLOWED", value: "YES", source: "MODERATOR", updatedAt: "2026-12-01T10:00:00Z" },
    { key: "WATER_BOWL", value: "NO", source: "MODERATOR", updatedAt: "2026-12-01T10:00:00Z" },
  ],
};

const ALL_SUMMARIES = [DEMO_PARK, DEMO_CAFE, MOCK_VERIFIED];

const DEMO_PARK_DETAIL = {
  ...DEMO_PARK,
  description:
    "Демонстрационная карточка парка для проверки поиска. Не является реальным местом.",
  visitingRules:
    "Демо-правила: выгул на поводке; в специально отмеченной зоне — без поводка.",
  phone: null,
  website: null,
  openingHours: null,
  source: "DEMO_FIXTURE",
  createdAt: "2026-12-22T10:00:00Z",
  updatedAt: "2026-12-22T10:00:00Z",
};

const MOCK_VERIFIED_DETAIL = {
  ...MOCK_VERIFIED,
  description: null,
  visitingRules: "Тестовые правила: только на поводке",
  phone: null,
  website: null,
  openingHours: null,
  source: "MODERATOR_IMPORT",
  createdAt: "2026-12-01T10:00:00Z",
  updatedAt: "2026-12-01T10:00:00Z",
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
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      token: "places-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile: OWNER_PROFILE,
    });
  });
}

async function signIn(page: Page): Promise<void> {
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
}

async function openMainTab(page: Page, name: string): Promise<void> {
  // Keyboard activation avoids the Next.js dev-tools badge overlapping the
  // bottom-left navigation item in mobile development mode.
  const link = page.getByRole("link", { name: name === "Сообщество" ? /^(Сообщество|Лента)$/ : name, exact: name !== "Сообщество" });
  await link.focus();
  await page.keyboard.press("Enter");
}

async function mockCategories(page: Page): Promise<void> {
  await page.route("**/api/v1/places/categories", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, CATEGORIES);
  });
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("owner searches nearest places, filters them and opens honest demo and verified details", async ({
  page,
}) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, "geolocation", {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => {
          success({
            coords: {
              latitude: 55.76,
              longitude: 37.64,
              accuracy: 20,
              altitude: null,
              altitudeAccuracy: null,
              heading: null,
              speed: null,
              toJSON: () => ({}),
            },
            timestamp: Date.now(),
            toJSON: () => ({}),
          } as GeolocationPosition);
        },
      },
    });
  });

  const nearbyRequests: URL[] = [];

  await mockLogin(page);
  await mockCategories(page);
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    nearbyRequests.push(url);

    let items = ALL_SUMMARIES;
    const category = url.searchParams.get("category");
    if (category) {
      items = items.filter((item) => item.category.slug === category);
    }
    if (url.searchParams.get("onlyVerified") === "true") {
      items = items.filter((item) => item.verificationStatus === "MODERATOR_VERIFIED");
    }
    for (const raw of url.searchParams.getAll("attribute")) {
      const [key, value] = raw.split(":");
      items = items.filter((item) =>
        item.attributes.some((attribute) => attribute.key === key && attribute.value === value),
      );
    }
    const query = url.searchParams.get("q")?.toLowerCase();
    if (query) {
      items = items.filter((item) =>
        `${item.name} ${item.address}`.toLowerCase().includes(query),
      );
    }

    const offset = Number(url.searchParams.get("offset") ?? "0");
    const limit = Number(url.searchParams.get("limit") ?? "20");
    await json(route, 200, {
      items: items.slice(offset, offset + limit),
      total: items.length,
      limit,
      offset,
    });
  });
  await page.route(`**/api/v1/places/${PARK_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, DEMO_PARK_DETAIL);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(`**/api/v1/places/${MOCK_VERIFIED_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, MOCK_VERIFIED_DETAIL);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(new RegExp(`/api/v1/places/${MOCK_VERIFIED_ID}/reviews/me$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 404, { code: "review_not_found", message: "Review not found" });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(new RegExp(`/api/v1/places/${MOCK_VERIFIED_ID}/reviews(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, averageRating: null, limit: 5, offset: 0 });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await signIn(page);
  await openMainTab(page, "Карта");
  await expect(page).toHaveURL(/\/map$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Карта");
  await expect(page.getByText("Демо-режим.")).toBeVisible();
  await expect(
    page.getByText(/Точное местоположение запрашивается только после нажатия «Искать рядом»/),
  ).toBeVisible();
  await expect(page.getByText("Поиск ещё не запущен")).toBeVisible();
  expect(nearbyRequests).toHaveLength(0);
  expect(
    await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth),
  ).toBe(false);

  // Opt-in geolocation: coordinates come from the browser callback and are sent
  // only to the nearby search endpoint.
  await page.getByRole("button", { name: "Искать рядом", exact: true }).click();
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 3. Показано: 3.",
  );
  expect(nearbyRequests).toHaveLength(1);
  expect(nearbyRequests[0].searchParams.get("lat")).toBe("55.76");
  expect(nearbyRequests[0].searchParams.get("lon")).toBe("37.64");
  expect(nearbyRequests[0].searchParams.get("radiusMeters")).toBe("5000");
  expect(nearbyRequests[0].searchParams.get("limit")).toBe("10");
  expect(nearbyRequests[0].searchParams.get("offset")).toBe("0");
  expect(nearbyRequests[0].searchParams.get("onlyVerified")).toBeNull();
  expect(nearbyRequests[0].searchParams.getAll("attribute")).toEqual([]);
  await expect(
    page.getByText("Поиск от вашего местоположения. Координаты не сохраняются."),
  ).toBeVisible();

  const parkCard = page.locator("article.place-card").filter({ hasText: DEMO_PARK.name });
  const cafeCard = page.locator("article.place-card").filter({ hasText: DEMO_CAFE.name });
  const verifiedCard = page
    .locator("article.place-card")
    .filter({ hasText: MOCK_VERIFIED.name });
  await expect(parkCard).toBeVisible();
  await expect(parkCard).toContainText("Демо-место · не проверено");
  await expect(parkCard).toContainText("340 м");
  await expect(parkCard).toContainText("Можно с собакой: Да");
  await expect(cafeCard).toContainText("1,3 км");
  await expect(verifiedCard).toContainText("Проверено модератором · 1 декабря 2026");

  // Fallback anchor: the center of the test city from the owner profile.
  await page.getByRole("button", { name: "Искать в центре города Москва" }).click();
  await expect.poll(() => nearbyRequests.length).toBe(2);
  expect(nearbyRequests[1].searchParams.get("lat")).toBe("55.751244");
  expect(nearbyRequests[1].searchParams.get("lon")).toBe("37.618423");
  await expect(page.getByText("Поиск от центра города Москва.")).toBeVisible();
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 3. Показано: 3.",
  );

  // Category + controlled-vocabulary attribute filter, AND semantics.
  await page.getByLabel("Категория").selectOption("cafe");
  await page.getByLabel("Терраса с собакой").selectOption("YES");
  await page.getByRole("button", { name: "Найти места" }).click();
  await expect.poll(() => nearbyRequests.length).toBe(3);
  expect(nearbyRequests[2].searchParams.get("category")).toBe("cafe");
  expect(nearbyRequests[2].searchParams.getAll("attribute")).toEqual(["TERRACE_ALLOWED:YES"]);
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 1. Показано: 1.",
  );
  await expect(page.locator("article.place-card")).toHaveCount(1);
  await expect(page.locator("article.place-card")).toContainText(DEMO_CAFE.name);

  // Only explicitly verified cards; demo fixtures never claim verification.
  await page.getByLabel("Категория").selectOption("");
  await page.getByLabel("Терраса с собакой").selectOption("");
  await page.getByRole("checkbox", { name: /Только проверенные модератором/ }).check();
  await page.getByRole("button", { name: "Найти места" }).click();
  await expect.poll(() => nearbyRequests.length).toBe(4);
  expect(nearbyRequests[3].searchParams.get("onlyVerified")).toBe("true");
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 1. Показано: 1.",
  );
  await expect(page.getByText(DEMO_PARK.name)).toHaveCount(0);
  await expect(page.locator("article.place-card")).toContainText(MOCK_VERIFIED.name);

  await page.getByRole("link", { name: `Подробнее: ${MOCK_VERIFIED.name}` }).click();
  await expect(page).toHaveURL(new RegExp(`/places/${MOCK_VERIFIED_ID}$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(MOCK_VERIFIED.name);
  await expect(page.getByText("Проверено модератором", { exact: true })).toBeVisible();
  await expect(page.getByText("1 декабря 2026").first()).toBeVisible();
  await expect(page.getByText("Импорт модератора")).toBeVisible();
  await expect(page.getByText("Описание не указано.")).toBeVisible();
  await expect(page.getByText("Телефон не указан")).toBeVisible();
  await expect(page.getByText("Сайт не указан")).toBeVisible();
  await expect(page.getByText("Часы работы не указаны")).toBeVisible();
  await expect(page.getByText("Тестовые правила: только на поводке")).toBeVisible();
  await expect(page.getByText("Источник: Проверено модератором").first()).toBeVisible();
  await expect(page.getByRole("button", { name: "Маршрут недоступен" })).toBeDisabled();
  await expect(page.getByText(/открытый вопрос №2/)).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Fresh map state after returning through the SPA: test query validation,
  // empty results, filter reset, and the demo place detail.
  await page.getByRole("link", { name: "К поиску мест" }).click();
  await expect(page).toHaveURL(/\/map$/);
  await expect(page.getByRole("button", { name: "Искать рядом", exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Искать рядом", exact: true }).click();
  await expect.poll(() => nearbyRequests.length).toBe(5);
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 3. Показано: 3.",
  );

  await page.getByLabel("Название или адрес").fill("a");
  await page.getByRole("button", { name: "Найти места" }).click();
  await expect(
    page.getByText("Введите хотя бы 2 символа для поиска по названию или адресу."),
  ).toBeVisible();
  expect(nearbyRequests).toHaveLength(5);

  await page.getByLabel("Название или адрес").fill("нет такого");
  await page.getByRole("button", { name: "Найти места" }).click();
  await expect.poll(() => nearbyRequests.length).toBe(6);
  expect(nearbyRequests[5].searchParams.get("q")).toBe("нет такого");
  await expect(page.getByText("Места не найдены")).toBeVisible();
  await expect(page.getByText("В выбранном радиусе и фильтрах ничего нет.")).toBeVisible();

  await page.getByRole("button", { name: "Сбросить фильтры" }).click();
  await expect.poll(() => nearbyRequests.length).toBe(7);
  expect(nearbyRequests[6].searchParams.get("q")).toBeNull();
  expect(await page.getByLabel("Название или адрес").inputValue()).toBe("");
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 3. Показано: 3.",
  );

  await page.getByRole("link", { name: `Подробнее: ${DEMO_PARK.name}` }).click();
  await expect(page).toHaveURL(new RegExp(`/places/${PARK_ID}$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(DEMO_PARK.name);
  await expect(page.getByText("Демо-место", { exact: true })).toBeVisible();
  await expect(page.getByText("Демо-место · не проверено")).toBeVisible();
  await expect(page.getByText("Демо-данные (фикстура)")).toBeVisible();
  await expect(page.getByText("Не проводилась")).toBeVisible();
  await expect(page.getByText(DEMO_PARK_DETAIL.description)).toBeVisible();
  await expect(page.getByText(DEMO_PARK_DETAIL.visitingRules)).toBeVisible();
  await expect(page.getByText("Телефон не указан")).toBeVisible();
  await expect(page.getByText("Сайт не указан")).toBeVisible();
  await expect(page.getByText("Часы работы не указаны")).toBeVisible();
  const offLeashRow = page.locator(".place-attribute").filter({ hasText: "Без поводка" });
  await expect(offLeashRow).toContainText("Только в специальной зоне");
  await expect(offLeashRow).toContainText("Источник: Демо-данные");
  await expect(page.getByRole("button", { name: "Маршрут недоступен" })).toBeDisabled();
  await expect(page.getByText(/открытый вопрос №2/)).toBeVisible();
  await expect(page.getByRole("link", { name: "К поиску мест" })).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("map explains denied geolocation and recovers from a failed search via city center", async ({
  page,
}) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, "geolocation", {
      configurable: true,
      value: {
        getCurrentPosition: (_success: PositionCallback, error?: PositionErrorCallback) => {
          error?.({
            code: 1,
            message: "denied",
            PERMISSION_DENIED: 1,
            POSITION_UNAVAILABLE: 2,
            TIMEOUT: 3,
          } as GeolocationPositionError);
        },
      },
    });
  });

  let failFirstNearby = true;
  let nearbyCount = 0;

  await mockLogin(page);
  await mockCategories(page);
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    nearbyCount += 1;
    if (failFirstNearby) {
      failFirstNearby = false;
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 200, { items: [DEMO_PARK], total: 1, limit: 10, offset: 0 });
  });

  await signIn(page);
  await openMainTab(page, "Карта");
  await expect(page.getByText("Поиск ещё не запущен")).toBeVisible();

  await page.getByRole("button", { name: "Искать рядом", exact: true }).click();
  await expect(
    page.getByText("Доступ к геолокации не разрешён. Можно искать от центра города."),
  ).toBeVisible();
  await expect(page.getByText("Точка поиска ещё не выбрана.")).toBeVisible();
  await expect(page.getByText("Поиск ещё не запущен")).toBeVisible();
  expect(nearbyCount).toBe(0);

  await page.getByRole("button", { name: "Искать в центре города Москва" }).click();
  await expect(page.getByText("Не удалось найти места")).toBeVisible();
  await expect(
    page.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  expect(nearbyCount).toBe(1);

  await page.getByRole("button", { name: "Повторить поиск" }).click();
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 1. Показано: 1.",
  );
  await expect(page.getByText("Поиск от центра города Москва.")).toBeVisible();
  await expect(
    page.locator("article.place-card").filter({ hasText: DEMO_PARK.name }),
  ).toBeVisible();
  expect(nearbyCount).toBe(2);
  await expectNoHorizontalOverflow(page);
});

test("guest can browse the public map, choose a city and open a place card without login", async ({
  page,
}) => {
  const searchUrls: URL[] = [];
  await mockCategories(page);
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [CITY]);
  });
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    searchUrls.push(new URL(route.request().url()));
    await json(route, 200, { items: [MOCK_VERIFIED], total: 1, limit: 10, offset: 0 });
  });
  await page.route(`**/api/v1/places/${MOCK_VERIFIED_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, MOCK_VERIFIED_DETAIL);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(new RegExp(`/api/v1/places/${MOCK_VERIFIED_ID}/reviews(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, averageRating: null, limit: 5, offset: 0 });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.goto("/map");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Карта");
  await expect(page.getByRole("heading", { name: "Город для поиска" })).toBeVisible();
  await page.getByRole("button", { name: "Москва", exact: true }).click();
  await expect(page.getByText("Выбран город: Москва.")).toBeVisible();
  await page.getByRole("button", { name: "Искать в центре города Москва" }).click();

  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 1. Показано: 1.",
  );
  expect(searchUrls).toHaveLength(1);
  expect(searchUrls[0].searchParams.get("lat")).toBe("55.751244");
  expect(searchUrls[0].searchParams.get("lon")).toBe("37.618423");
  await expect(
    page.locator("article.place-card").filter({ hasText: MOCK_VERIFIED.name }),
  ).toBeVisible();

  await page.getByRole("link", { name: `Подробнее: ${MOCK_VERIFIED.name}` }).click();
  await expect(page).toHaveURL(new RegExp(`/places/${MOCK_VERIFIED_ID}$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(MOCK_VERIFIED.name);
  await expect(page.getByRole("heading", { name: "Статус и источник" })).toBeVisible();
  await expect(
    page.getByText("Публичные отзывы видны без входа. Чтобы оставить отзыв или пожаловаться"),
  ).toBeVisible();
  await expect(
    page.getByRole("region", { name: "Отзывы" }).getByRole("link", { name: "Войти" }),
  ).toHaveAttribute("href", "/login");
  await expect(page.getByRole("button", { name: "Отправить отзыв на модерацию" })).toHaveCount(0);
  await expect(page.getByText("Нужно войти в аккаунт")).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});
