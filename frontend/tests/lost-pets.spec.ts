import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for lost-pet report flows. None of these records
// are shipped or seeded in the application.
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
  email: "lost-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
};

const DOG_PHOTO = {
  id: "44444444-4444-4444-8444-444444444444",
  mimeType: "image/jpeg",
  sizeBytes: 256,
  createdAt: "2026-12-20T09:00:00Z",
  downloadUrl: "https://storage.example.test/doghood-private/photo/pet.jpg?X-Amz-Expires=300",
  downloadUrlExpiresAt: "2026-12-22T12:05:00Z",
};

const DOG_ID = "33333333-3333-4333-8333-333333333333";
const DOG_WITH_PHOTO = {
  id: DOG_ID,
  name: "Бим",
  breed: "Метис",
  birthDate: null,
  sex: "MALE",
  notes: "Личные заметки владельца",
  publicProfile: false,
  photo: DOG_PHOTO,
  createdAt: "2026-12-20T09:00:00Z",
  updatedAt: "2026-12-20T09:00:00Z",
};
const DOG_WITHOUT_PHOTO = {
  id: "33333333-3333-4333-8333-333333333334",
  name: "Лайка",
  breed: null,
  birthDate: null,
  sex: "FEMALE",
  notes: null,
  publicProfile: false,
  photo: null,
  createdAt: "2026-12-20T09:00:00Z",
  updatedAt: "2026-12-20T09:00:00Z",
};

const OWN_ACTIVE = {
  id: "lost-mock-own-active",
  reportType: "LOST",
  status: "ACTIVE",
  petName: "Бим",
  description: "Потерялся у метро, очень ласковый, в красном ошейнике.",
  approximateArea: "Район Сокол, у парка",
  approxLat: 55.12,
  approxLon: 37.65,
  eventAt: "2026-12-20T09:00:00Z",
  contact: "+7 913 000-00-01",
  cityId: CITY.id,
  cityName: "Москва",
  dog: { name: "Бим", breed: "Метис", sex: "MALE", photo: DOG_PHOTO },
  createdAt: "2026-12-20T10:00:00Z",
  updatedAt: "2026-12-21T10:00:00Z",
  publishedAt: "2026-12-21T10:00:00Z",
  expiresAt: "2027-01-20T10:00:00Z",
  closedAt: null,
  moderatedAt: "2026-12-21T10:00:00Z",
};

const FOUND_REPORT = {
  id: "lost-mock-found",
  reportType: "FOUND",
  status: "ACTIVE",
  petName: null,
  description: "Найден рыжий пёс в ошейнике возле детской площадки.",
  approximateArea: "Двор у детской площадки",
  approxLat: null,
  approxLon: null,
  eventAt: "2026-12-21T10:30:00Z",
  contact: "@finders_telegram",
  cityId: CITY.id,
  cityName: "Москва",
  dog: null,
  createdAt: "2026-12-21T11:00:00Z",
  updatedAt: "2026-12-21T12:00:00Z",
  publishedAt: "2026-12-21T12:00:00Z",
  expiresAt: "2027-01-20T12:00:00Z",
  closedAt: null,
  moderatedAt: "2026-12-21T12:00:00Z",
};

const THIRD_REPORT = {
  id: "lost-mock-third",
  reportType: "LOST",
  status: "ACTIVE",
  petName: "Без фото",
  description: "Пропала собака без профиля, серая шерсть, боится громких звуков.",
  approximateArea: "Район Северный",
  approxLat: 55.7,
  approxLon: 37.6,
  eventAt: "2026-12-20T13:00:00Z",
  contact: "+7 913 000-00-03",
  cityId: CITY.id,
  cityName: "Москва",
  dog: null,
  createdAt: "2026-12-20T14:00:00Z",
  updatedAt: "2026-12-20T15:00:00Z",
  publishedAt: "2026-12-20T15:00:00Z",
  expiresAt: "2027-01-19T15:00:00Z",
  closedAt: null,
  moderatedAt: "2026-12-20T15:00:00Z",
};

const OWN_PENDING = {
  ...OWN_ACTIVE,
  id: "lost-mock-own-pending",
  status: "NEEDS_REVIEW",
  petName: "На модерации пёс",
  description: "Описание нового объявления, которое ждёт проверки модератором.",
  approximateArea: "Район Западный",
  approxLat: null,
  approxLon: null,
  dog: null,
  publishedAt: null,
  expiresAt: null,
  moderatedAt: null,
  createdAt: "2026-12-22T09:00:00Z",
  updatedAt: "2026-12-22T09:00:00Z",
};

const OWN_EXPIRED = {
  ...OWN_ACTIVE,
  id: "lost-mock-own-expired",
  status: "EXPIRED",
  petName: "Старое объявление",
  description: "Старое объявление о пропавшей собаке, срок действия истёк.",
  approximateArea: "Район Южный",
  approxLat: null,
  approxLon: null,
  dog: null,
  publishedAt: "2026-11-01T10:00:00Z",
  expiresAt: "2026-12-01T10:00:00Z",
  closedAt: null,
  moderatedAt: "2026-11-01T10:00:00Z",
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

async function mockLogin(page: Page, profile: unknown): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      token: "lost-pets-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile,
    });
  });
}

// Community pages are traversed on the way to the lost-pet board in these tests.
async function mockCommunityEmpty(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, []);
  });
}

async function signIn(page: Page, email: string): Promise<void> {
  await page.goto("/login");
  await page.getByLabel("Email").fill(email);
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

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("owner browses the local lost-pet feed, closes an active report and filters by type", async ({
  page,
}) => {
  const closedIds = new Set<string>();
  const extraReports = Array.from({ length: 8 }, (_, index) => ({
    ...THIRD_REPORT,
    id: `lost-mock-extra-${index + 1}`,
    petName: `Дополнительное объявление ${index + 1}`,
    description: `Тестовое описание дополнительного объявления номер ${index + 1}.`,
    approximateArea: `Район Тестовый ${index + 1}`,
    publishedAt: `2026-12-19T${String(10 + index).padStart(2, "0")}:00:00Z`,
    expiresAt: "2027-01-18T10:00:00Z",
    createdAt: `2026-12-19T${String(10 + index).padStart(2, "0")}:00:00Z`,
    updatedAt: `2026-12-19T${String(10 + index).padStart(2, "0")}:00:00Z`,
  }));
  // 11 active reports: first page (limit 10) ends with extra-8, the 11th is THIRD_REPORT.
  const feedBase = [OWN_ACTIVE, FOUND_REPORT, ...extraReports, THIRD_REPORT];
  let mineItems: Array<Record<string, unknown>> = [OWN_ACTIVE, OWN_PENDING, OWN_EXPIRED];
  const feedRequests: URL[] = [];
  const closeRequests: string[] = [];

  await mockLogin(page, OWNER_PROFILE);
  await mockCommunityEmpty(page);
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    feedRequests.push(url);
    const type = url.searchParams.get("type");
    const query = (url.searchParams.get("q") ?? "").trim().toLowerCase();
    const limit = Number(url.searchParams.get("limit") ?? "20");
    const offset = Number(url.searchParams.get("offset") ?? "0");
    const visible = feedBase.filter(
      (item) =>
        !closedIds.has(item.id) &&
        (!type || item.reportType === type) &&
        (!query ||
          [item.petName, item.description, item.approximateArea].some((value) =>
            (value ?? "").toLowerCase().includes(query),
          )),
    );
    await json(route, 200, {
      items: visible.slice(offset, offset + limit),
      total: visible.length,
      limit,
      offset,
    });
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/mine$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, mineItems);
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/[^/]+\/close$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    const id = decodeURIComponent(url.pathname.split("/").at(-2) ?? "");
    if (route.request().method() !== "POST" || id !== OWN_ACTIVE.id) {
      await json(route, 404, { code: "lost_pet_report_not_found", message: "Not found" });
      return;
    }
    closeRequests.push(url.pathname);
    closedIds.add(id);
    const closed = {
      ...OWN_ACTIVE,
      status: "CLOSED",
      closedAt: "2026-12-22T13:00:00Z",
      updatedAt: "2026-12-22T13:00:00Z",
    };
    mineItems = mineItems.map((item) => (item.id === id ? closed : item));
    await json(route, 200, closed);
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Сообщество");
  await expect(page.getByRole("link", { name: "Открыть доску объявлений" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть доску объявлений" }).click();
  await expect(page).toHaveURL(/\/lost-pets$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Потеряшки");
  await expect(
    page.getByText(/Точные координаты не публикуются и не сохраняются/),
  ).toBeVisible();
  await expect(page.getByRole("link", { name: "Подать объявление" })).toBeVisible();

  const feedSection = page.getByRole("region", { name: "Активные объявления" });
  const mineSection = page.getByRole("region", { name: "Мои объявления" });

  // First page: 10 of 11 active reports.
  await expect(feedSection.locator(".lost-pet-summary")).toHaveText(
    "Найдено объявлений: 11. Показано: 10.",
  );
  await expect(mineSection.locator(".lost-pet-summary")).toHaveCount(0);
  const feedCards = feedSection.locator("article.lost-pet-card");
  await expect(feedCards).toHaveCount(10);

  const bimCard = feedSection.locator("article.lost-pet-card").filter({ hasText: "Бим" });
  await expect(bimCard).toContainText("Пропала собака");
  await expect(bimCard).toContainText("Потерялся у метро, очень ласковый, в красном ошейнике.");
  await expect(bimCard).toContainText("Приблизительная зона");
  await expect(bimCard).toContainText("Район Сокол, у парка");
  await expect(bimCard).toContainText("55.12, 37.65");
  await expect(bimCard).toContainText("Контакт для связи");
  await expect(bimCard).toContainText("+7 913 000-00-01");
  await expect(bimCard).toContainText("Метис · Кобель");
  await expect(bimCard).toContainText("Данные из профиля собаки, привязанного автором объявления.");
  await expect(bimCard.getByAltText("Фото собаки Бим")).toBeVisible();

  const foundCard = feedSection.locator("article.lost-pet-card").filter({
    hasText: "Найден рыжий пёс",
  });
  await expect(foundCard).toContainText("Найдена собака");
  await expect(foundCard).toContainText("Кличка не указана");
  await expect(foundCard).toContainText("Двор у детской площадки");
  await expect(foundCard).toContainText("Не указаны — достаточно текстового ориентира");

  // Own reports show honest statuses; only an active one can be closed.
  const ownCards = mineSection.locator("article.lost-pet-card");
  await expect(ownCards).toHaveCount(3);
  const ownBim = ownCards.filter({ hasText: "Потерялся у метро" });
  await expect(ownBim).toContainText("Активно");
  await expect(ownBim).toContainText("Объявление опубликовано в ленте города Москва.");
  await expect(ownBim.getByRole("button", { name: "Закрыть объявление" })).toBeVisible();
  const ownPending = ownCards.filter({ hasText: "На модерации пёс" });
  await expect(ownPending).toContainText("На модерации");
  await expect(ownPending).toContainText("Видно только вам, пока модератор не проверит объявление.");
  await expect(ownPending.getByRole("button", { name: "Закрыть объявление" })).toHaveCount(0);
  const ownExpired = ownCards.filter({ hasText: "Старое объявление" });
  await expect(ownExpired).toContainText("Срок истёк");
  await expect(ownExpired).toContainText(
    "Срок действия объявления истёк — в активной ленте оно не показывается.",
  );
  await expect(ownExpired.getByRole("button", { name: "Закрыть объявление" })).toHaveCount(0);

  // Load more requests the next page using the fetched offset.
  await expect(feedSection.getByText("Без фото")).toHaveCount(0);
  await feedSection.getByRole("button", { name: "Показать ещё" }).click();
  await expect(feedCards).toHaveCount(11);
  await expect(
    feedSection.locator("article.lost-pet-card").filter({ hasText: "Без фото" }),
  ).toBeVisible();
  expect(feedRequests.some((url) => url.searchParams.get("offset") === "10")).toBe(true);
  await expect(feedSection.locator(".lost-pet-summary")).toHaveText(
    "Найдено объявлений: 11. Показано: 11.",
  );
  await expect(feedSection.getByRole("button", { name: "Показать ещё" })).toHaveCount(0);

  // Closing removes the report from own active state and from the public feed.
  await ownBim.getByRole("button", { name: "Закрыть объявление" }).click();
  await expect(
    page.getByText("Объявление закрыто и больше не показывается в активных."),
  ).toBeVisible();
  expect(closeRequests).toEqual([`/api/v1/lost-pet-reports/${OWN_ACTIVE.id}/close`]);
  await expect(ownBim).toContainText("Закрыто");
  await expect(ownBim).toContainText("Объявление закрыто и не показывается в активной ленте.");
  await expect(ownBim.getByRole("button", { name: "Закрыть объявление" })).toHaveCount(0);
  await expect(
    feedSection.locator("article.lost-pet-card").filter({ hasText: "Потерялся у метро" }),
  ).toHaveCount(0);
  await expect(feedSection.locator("article.lost-pet-card")).toHaveCount(10);
  await expect(feedSection.locator(".lost-pet-summary")).toHaveText(
    "Найдено объявлений: 10. Показано: 10.",
  );

  // Type filter is sent to the server and only matching reports remain.
  await page.getByLabel("Тип объявления").selectOption("FOUND");
  await expect
    .poll(() => feedRequests.some((url) => url.searchParams.get("type") === "FOUND"))
    .toBe(true);
  const foundRequest = feedRequests.find((url) => url.searchParams.get("type") === "FOUND");
  expect(foundRequest?.searchParams.get("limit")).toBe("10");
  expect(foundRequest?.searchParams.get("offset")).toBe("0");
  await expect(feedSection.locator(".lost-pet-summary")).toHaveText(
    "Найдено объявлений: 1. Показано: 1.",
  );
  await expect(feedSection.locator("article.lost-pet-card")).toHaveCount(1);
  await expect(feedSection.locator("article.lost-pet-card")).toContainText("Найдена собака");

  await page.getByLabel("Тип объявления").selectOption("ALL");
  await expect(feedSection.locator(".lost-pet-summary")).toHaveText(
    "Найдено объявлений: 10. Показано: 10.",
  );
  await expect(feedSection.locator("article.lost-pet-card")).toHaveCount(10);
  await expect(ownCards).toHaveCount(3);

  // Text search is server-side and combines with the type filter; one-character
  // queries are rejected before any request is sent.
  await feedSection.getByLabel("Поиск по объявлениям").fill("Б");
  await feedSection.getByRole("button", { name: "Найти" }).click();
  await expect(feedSection.getByText("Введите минимум 2 символа для поиска.")).toBeVisible();
  const requestsBeforeSearch = feedRequests.length;

  await feedSection.getByLabel("Поиск по объявлениям").fill("  северный  ");
  await feedSection.getByRole("button", { name: "Найти" }).click();
  await expect
    .poll(() => feedRequests.some((url) => url.searchParams.get("q") === "северный"))
    .toBe(true);
  const searchRequest = feedRequests.find((url) => url.searchParams.get("q") === "северный");
  expect(searchRequest?.searchParams.get("offset")).toBe("0");
  expect(feedRequests.length).toBeGreaterThan(requestsBeforeSearch);
  await expect(feedSection.locator(".lost-pet-summary")).toHaveText(
    "Найдено объявлений: 1. Показано: 1.",
  );
  await expect(feedSection.locator("article.lost-pet-card")).toContainText("Без фото");
  await expect(feedSection.getByText(/Поиск: «северный»/)).toBeVisible();

  await feedSection.getByLabel("Поиск по объявлениям").fill("нет такого объявления");
  await feedSection.getByRole("button", { name: "Найти" }).click();
  await expect(feedSection.getByText("По этому запросу активных объявлений не найдено.")).toBeVisible();
  await feedSection.getByRole("button", { name: "Сбросить" }).click();
  await expect(feedSection.locator(".lost-pet-summary")).toHaveText(
    "Найдено объявлений: 10. Показано: 10.",
  );
  await expect(feedSection.locator("article.lost-pet-card")).toHaveCount(10);
  await expectNoHorizontalOverflow(page);
});

test("owner creates a lost-pet report with validation, linked dog and rounded opt-in coordinates", async ({
  page,
}) => {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, "geolocation", {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => {
          success({
            coords: {
              latitude: 55.123456,
              longitude: 37.654321,
              accuracy: 15,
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

  const createdBodies: Array<Record<string, unknown>> = [];

  await mockLogin(page, OWNER_PROFILE);
  await mockCommunityEmpty(page);
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as Record<string, unknown>;
      createdBodies.push(body);
      await json(route, 201, {
        id: "lost-mock-created",
        reportType: body.reportType,
        status: "NEEDS_REVIEW",
        petName: body.dogId ? DOG_WITH_PHOTO.name : (body.petName ?? null),
        description: body.description,
        approximateArea: body.approximateArea,
        approxLat: body.approxLat ?? null,
        approxLon: body.approxLon ?? null,
        eventAt: body.eventAt ?? null,
        contact: body.contact ?? null,
        cityId: CITY.id,
        cityName: CITY.name,
        dog: body.dogId
          ? { name: DOG_WITH_PHOTO.name, breed: DOG_WITH_PHOTO.breed, sex: "MALE", photo: DOG_PHOTO }
          : null,
        createdAt: "2026-12-22T12:00:00Z",
        updatedAt: "2026-12-22T12:00:00Z",
        publishedAt: null,
        expiresAt: null,
        closedAt: null,
        moderatedAt: null,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/dogs$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [DOG_WITH_PHOTO, DOG_WITHOUT_PHOTO]);
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await page.getByRole("link", { name: "Открыть доску объявлений" }).click();
  await expect(page).toHaveURL(/\/lost-pets$/);
  await page.getByRole("link", { name: "Подать объявление" }).click();
  await expect(page).toHaveURL(/\/lost-pets\/new$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подать объявление");

  await expect(page.getByRole("radio", { name: "Пропала собака" })).toBeChecked();
  await expect(page.getByLabel("Привязать профиль собаки")).toBeVisible();

  // Client-side validation blocks empty/invalid forms without a request.
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(
    page.getByText("Опишите собаку и обстоятельства — минимум 10 символов."),
  ).toBeVisible();
  expect(createdBodies).toHaveLength(0);

  await page.getByLabel("Привязать профиль собаки").selectOption(DOG_ID);
  await expect(page.getByLabel("Кличка (если известна)")).toHaveCount(0);
  await expect(
    page.getByText(/Кличка, порода, пол и фото будут взяты из профиля собаки «Бим»/),
  ).toBeVisible();

  await page
    .getByLabel("Описание")
    .fill("Потерялся у метро, очень ласковый, в красном ошейнике.");
  await page.getByLabel("Приблизительный район и ориентир").fill("  Район Сокол, у парка  ");
  await page.getByLabel("Когда собака пропала").fill("2026-12-20T10:30");
  await page.getByLabel("Контакт для связи").fill("  +7 913 000-00-01  ");
  await page.getByLabel("Примерная широта").fill("55.1");
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(
    page.getByText("Укажите обе приблизительные координаты или оставьте оба поля пустыми."),
  ).toBeVisible();
  expect(createdBodies).toHaveLength(0);

  // Geolocation is opt-in; the mock returns precise coords that are rounded
  // in the browser before they are placed in the form or sent to the server.
  await page
    .getByRole("button", { name: "Взять примерные координаты из геолокации" })
    .click();
  await expect(page.getByLabel("Примерная широта")).toHaveValue("55.12");
  await expect(page.getByLabel("Примерная долгота")).toHaveValue("37.65");
  await expect(
    page.getByText("Координаты округлены примерно до 1 км и будут сохранены только в таком виде."),
  ).toBeVisible();

  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(
    page.getByRole("heading", { name: "Объявление отправлено на модерацию" }),
  ).toBeVisible();
  await expect(
    page.getByText(/появится в ленте города Москва для всех пользователей города/),
  ).toBeVisible();
  expect(createdBodies).toHaveLength(1);
  expect(createdBodies[0]).toMatchObject({
    reportType: "LOST",
    description: "Потерялся у метро, очень ласковый, в красном ошейнике.",
    approximateArea: "Район Сокол, у парка",
    dogId: DOG_ID,
    approxLat: 55.12,
    approxLon: 37.65,
    contact: "+7 913 000-00-01",
  });
  expect(typeof createdBodies[0].eventAt).toBe("string");
  expect(createdBodies[0].eventAt).not.toBe("");
  const sentText = JSON.stringify(createdBodies[0]);
  expect(sentText).not.toContain("55.123456");
  expect(sentText).not.toContain("37.654321");
  expect(sentText).not.toContain("petName");
  await expect(page.getByRole("link", { name: "Перейти к объявлениям" })).toBeVisible();

  // The form can be reset; FOUND reports do not link to own dog profiles.
  await page.getByRole("button", { name: "Подать ещё одно" }).click();
  await expect(page.getByRole("heading", { name: "Новое объявление" })).toBeVisible();
  await expect(page.getByLabel("Описание")).toHaveValue("");
  await expect(page.getByLabel("Привязать профиль собаки")).toHaveValue("");
  await expect(page.getByLabel("Примерная широта")).toHaveValue("");
  await page.getByRole("radio", { name: "Найдена собака" }).check();
  await expect(page.getByLabel("Привязать профиль собаки")).toHaveCount(0);
  await expect(page.getByText(/Найденная собака не привязывается к вашему профилю/)).toBeVisible();
  await expect(page.getByLabel("Кличка (если известна)")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("lost-pet screens require login, recover from load errors and explain denied geolocation", async ({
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

  // Guest can read the public board after choosing a city; creation still needs login.
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [CITY]);
  });
  await page.goto("/lost-pets");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Потеряшки");
  await expect(page.getByRole("link", { name: "Войти, чтобы подать" })).toHaveAttribute(
    "href",
    "/login",
  );
  await expect(page.getByRole("heading", { name: "Город объявлений" })).toBeVisible();
  await expect(page.getByText("Выберите город", { exact: true })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Мои объявления" })).toHaveCount(0);
  await page.goto("/lost-pets/new");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подать объявление");
  await expect(page.getByText("Нужно войти в аккаунт")).toBeVisible();

  let failFeed = true;
  const createdBodies: Array<Record<string, unknown>> = [];

  await mockLogin(page, OWNER_PROFILE);
  await mockCommunityEmpty(page);
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      if (failFeed) {
        await json(route, 500, { code: "internal_error", message: "Internal error" });
        return;
      }
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as Record<string, unknown>;
      createdBodies.push(body);
      await json(route, 201, {
        id: "lost-mock-created-found",
        reportType: body.reportType,
        status: "NEEDS_REVIEW",
        petName: body.petName ?? null,
        description: body.description,
        approximateArea: body.approximateArea,
        approxLat: null,
        approxLon: null,
        cityId: CITY.id,
        cityName: CITY.name,
        dog: null,
        createdAt: "2026-12-22T12:30:00Z",
        updatedAt: "2026-12-22T12:30:00Z",
        publishedAt: null,
        expiresAt: null,
        closedAt: null,
        moderatedAt: null,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/dogs$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, []);
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await page.getByRole("link", { name: "Открыть доску объявлений" }).click();
  await expect(page).toHaveURL(/\/lost-pets$/);

  const feedSection = page.getByRole("region", { name: "Активные объявления" });
  const mineSection = page.getByRole("region", { name: "Мои объявления" });
  await expect(feedSection.getByText("Не удалось загрузить объявления")).toBeVisible();
  failFeed = false;
  await feedSection.getByRole("button", { name: "Повторить" }).click();
  await expect(feedSection.getByText("Активных объявлений нет")).toBeVisible();
  await expect(mineSection.getByText("Вы ещё не подавали объявлений")).toBeVisible();
  await mineSection.getByRole("link", { name: "Создать объявление" }).click();
  await expect(page).toHaveURL(/\/lost-pets\/new$/);

  // FOUND form with no dogs, denied geolocation and manual validation.
  await expect(page.getByRole("heading", { name: "Новое объявление" })).toBeVisible();
  await page.getByRole("radio", { name: "Найдена собака" }).check();
  await expect(page.getByLabel("Привязать профиль собаки")).toHaveCount(0);
  await expect(
    page.getByText(/Найденная собака не привязывается к вашему профилю/),
  ).toBeVisible();

  await page
    .getByRole("button", { name: "Взять примерные координаты из геолокации" })
    .click();
  await expect(
    page.getByText(
      "Доступ к геолокации не разрешён. Можно указать примерные координаты вручную или оставить поля пустыми.",
    ),
  ).toBeVisible();

  await page.getByLabel("Кличка (если известна)").fill("  Рыжий  ");
  await page.getByLabel("Описание").fill("Найден пёс возле остановки, ищем хозяина.");
  await page.getByLabel("Приблизительный район и ориентир").fill("Остановка у школы");
  await page.getByLabel("Когда собака найдена").fill("2026-12-21T09:15");
  await page.getByLabel("Контакт для связи").fill("@finders_telegram");
  await page.getByLabel("Примерная широта").fill("100");
  await page.getByLabel("Примерная долгота").fill("37");
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(page.getByText("Широта должна быть числом от -90 до 90.")).toBeVisible();
  expect(createdBodies).toHaveLength(0);

  await page.getByRole("button", { name: "Очистить координаты" }).click();
  await expect(page.getByLabel("Примерная широта")).toHaveValue("");
  await expect(page.getByLabel("Примерная долгота")).toHaveValue("");
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(
    page.getByRole("heading", { name: "Объявление отправлено на модерацию" }),
  ).toBeVisible();
  expect(createdBodies).toHaveLength(1);
  expect(createdBodies[0]).toMatchObject({
    reportType: "FOUND",
    description: "Найден пёс возле остановки, ищем хозяина.",
    approximateArea: "Остановка у школы",
    petName: "Рыжий",
    contact: "@finders_telegram",
  });
  expect(typeof createdBodies[0].eventAt).toBe("string");
  expect(createdBodies[0].eventAt).not.toBe("");
  expect(Object.keys(createdBodies[0])).not.toContain("dogId");
  expect(Object.keys(createdBodies[0])).not.toContain("approxLat");
  await expectNoHorizontalOverflow(page);
});
