import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P1-5 public dog card discovery and reports.
// None of these records are shipped or seeded in the application.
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

const PROFILE = {
  id: "public-dogs-owner",
  email: "public-dogs@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const BIM = {
  id: "dog-public-1",
  name: "Бим",
  breed: "Корги",
  sex: "MALE",
  ageMonths: 27,
  photo: null,
};

const LAIKA = {
  id: "dog-public-2",
  name: "Лайка",
  breed: null,
  sex: "FEMALE",
  ageMonths: null,
  photo: null,
};

const ALL_DOGS = [BIM, LAIKA];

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

function filterDogs(url: URL): Array<typeof BIM | typeof LAIKA> {
  const q = (url.searchParams.get("q") ?? "").trim().toLowerCase();
  const sex = url.searchParams.get("sex");
  return ALL_DOGS.filter((dog) => {
    if (sex && dog.sex !== sex) return false;
    if (q && !`${dog.name} ${dog.breed ?? ""}`.toLowerCase().includes(q)) return false;
    return true;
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

async function mockLoginAndShell(page: Page): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "public-dogs-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
      profile: PROFILE,
    });
  });
  await page.route("**/api/v1/me", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, PROFILE);
  });
  await page.route(/\/api\/v1\/reminders(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
}

async function openMainTab(page: Page, name: string): Promise<void> {
  // Keyboard activation avoids the Next.js dev-tools badge overlapping the
  // bottom-left navigation item in mobile development mode.
  const link = page.getByRole("link", { name: name === "Сообщество" ? /^(Сообщество|Лента)$/ : name, exact: name !== "Сообщество" });
  await link.focus();
  await page.keyboard.press("Enter");
}

test("guest selects a city, searches and filters public dog cards, and opens one", async ({
  page,
}) => {
  const requests: URL[] = [];
  await mockCities(page);
  await page.route(/\/api\/v1\/public\/dogs(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    requests.push(url);
    const items = filterDogs(url);
    await json(route, 200, {
      items,
      total: items.length,
      limit: Number(url.searchParams.get("limit") ?? 20),
      offset: Number(url.searchParams.get("offset") ?? 0),
    });
  });
  await page.route("**/api/v1/public/dogs/dog-public-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, BIM);
  });

  await page.goto("/dogs");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Публичные карточки");
  await expect(page.getByRole("heading", { name: "Город каталога" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Каталог публичных карточек" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Выберите город" })).toBeVisible();
  await expect(
    page.locator(".place-toolbar").getByRole("link", { name: "Войти", exact: true }),
  ).toHaveAttribute("href", "/login");
  await expect(page.getByRole("button", { name: "Найти" })).toBeDisabled();
  await expectNoHorizontalOverflow(page);

  await selectMoscow(page);
  await expect(page.getByText("Найдено карточек: 2. Показано: 2.")).toBeVisible();
  await expect(
    page.locator(".public-dog-directory .form-hint").filter({ hasText: "Город: Москва." }),
  ).toBeVisible();
  const bimTile = page.locator(".public-dog-tile").filter({ hasText: "Бим" });
  await expect(bimTile).toContainText("Корги");
  await expect(bimTile).toContainText("Мальчик");
  await expect(bimTile).toContainText("2 года 3 мес.");
  const laikaTile = page.locator(".public-dog-tile").filter({ hasText: "Лайка" });
  await expect(laikaTile).toContainText("Порода не указана");
  await expect(laikaTile).toContainText("Девочка");
  await expect(laikaTile).toContainText("Возраст не указан");
  expect(requests).toHaveLength(1);
  expect(requests[0].searchParams.get("cityId")).toBe(CITY.id);
  expect(requests[0].searchParams.get("limit")).toBe("20");
  expect(requests[0].searchParams.get("offset")).toBe("0");
  expect(requests[0].searchParams.get("q")).toBeNull();
  expect(requests[0].searchParams.get("sex")).toBeNull();
  await expect(page.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Сбросить" })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);

  // Search is trimmed on the client and sent as q; the server result drives the list.
  await page.getByLabel("Кличка или порода").fill("  корги  ");
  await page.getByRole("button", { name: "Найти" }).click();
  await expect(page.getByText("Найдено карточек: 1. Показано: 1.")).toBeVisible();
  await expect(page.getByText("Фильтры: запрос «корги».")).toBeVisible();
  await expect(page.getByRole("link", { name: "Бим", exact: true })).toBeVisible();
  await expect(page.getByRole("link", { name: "Лайка", exact: true })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Сбросить" })).toBeVisible();
  expect(requests).toHaveLength(2);
  expect(requests[1].searchParams.get("cityId")).toBe(CITY.id);
  expect(requests[1].searchParams.get("q")).toBe("корги");
  expect(requests[1].searchParams.get("sex")).toBeNull();

  await page.getByLabel("Пол").selectOption("MALE");
  await expect(page.getByText("Фильтры: запрос «корги», пол — Мальчик.")).toBeVisible();
  await expect(page.getByText("Найдено карточек: 1. Показано: 1.")).toBeVisible();
  expect(requests).toHaveLength(3);
  expect(requests[2].searchParams.get("q")).toBe("корги");
  expect(requests[2].searchParams.get("sex")).toBe("MALE");

  await page.getByLabel("Пол").selectOption("FEMALE");
  await expect(page.getByRole("heading", { name: "Ничего не найдено" })).toBeVisible();
  await expect(
    page.getByText("Поиск идёт только по кличке и породе среди публичных карточек выбранного города."),
  ).toBeVisible();
  await expect(page.getByText(/Найдено карточек:/)).toHaveCount(0);
  expect(requests).toHaveLength(4);
  expect(requests[3].searchParams.get("sex")).toBe("FEMALE");
  await expectNoHorizontalOverflow(page);

  await page.getByRole("button", { name: "Сбросить" }).click();
  await expect(page.getByText("Найдено карточек: 2. Показано: 2.")).toBeVisible();
  await expect(page.getByLabel("Кличка или порода")).toHaveValue("");
  await expect(page.getByLabel("Пол")).toHaveValue("ALL");
  await expect(page.getByText(/Фильтры:/)).toHaveCount(0);
  expect(requests).toHaveLength(5);
  expect(requests[4].searchParams.get("cityId")).toBe(CITY.id);
  expect(requests[4].searchParams.get("q")).toBeNull();
  expect(requests[4].searchParams.get("sex")).toBeNull();

  await page.getByRole("link", { name: "Бим", exact: true }).click();
  await expect(page).toHaveURL(/\/dogs\/dog-public-1$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Бим");
  await expect(page.locator(".public-dog-card__meta")).toContainText("Корги");
  await expect(page.locator(".public-dog-card__meta")).toContainText("Мальчик");
  await expect(
    page.getByRole("link", { name: "Войти, чтобы пожаловаться" }),
  ).toHaveAttribute("href", "/login");
  await expect(page.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);
  await expect(
    page.getByRole("link", { name: "Все публичные карточки" }),
  ).toHaveAttribute("href", "/dogs");
  await expectNoHorizontalOverflow(page);
});

test("guest sees a rate-limit error on the dog directory, retries and loads more", async ({
  page,
}) => {
  let directoryCalls = 0;
  const requests: URL[] = [];
  await mockCities(page);
  await page.route(/\/api\/v1\/public\/dogs(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    requests.push(url);
    directoryCalls += 1;
    if (directoryCalls === 1) {
      await route.fulfill({
        status: 429,
        headers: { ...CORS_HEADERS, "Retry-After": "30" },
        contentType: "application/json",
        body: JSON.stringify({ code: "rate_limited", message: "Too many requests" }),
      });
      return;
    }
    const offset = Number(url.searchParams.get("offset") ?? 0);
    if (offset === 0) {
      await json(route, 200, { items: [BIM], total: 2, limit: 20, offset: 0 });
      return;
    }
    await json(route, 200, { items: [LAIKA], total: 2, limit: 20, offset: 1 });
  });

  await page.goto("/dogs");
  await selectMoscow(page);
  await expect(page.getByRole("heading", { name: "Не удалось загрузить карточки" })).toBeVisible();
  await expect(page.getByText("Слишком много запросов. Попробуйте чуть позже.")).toBeVisible();
  await expect(page.getByRole("button", { name: "Показать ещё" })).toHaveCount(0);
  expect(directoryCalls).toBe(1);

  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(page.getByText("Найдено карточек: 2. Показано: 1.")).toBeVisible();
  await expect(page.getByRole("link", { name: "Бим", exact: true })).toBeVisible();
  await expect(page.getByRole("link", { name: "Лайка", exact: true })).toHaveCount(0);
  const loadMore = page.getByRole("button", { name: "Показать ещё" });
  await expect(loadMore).toBeVisible();
  expect(directoryCalls).toBe(2);

  await loadMore.click();
  await expect(page.getByText("Найдено карточек: 2. Показано: 2.")).toBeVisible();
  await expect(page.getByRole("link", { name: "Лайка", exact: true })).toBeVisible();
  await expect(page.getByRole("link", { name: "Бим", exact: true })).toBeVisible();
  await expect(page.getByRole("button", { name: "Показать ещё" })).toHaveCount(0);
  expect(directoryCalls).toBe(3);
  expect(requests[1].searchParams.get("offset")).toBe("0");
  expect(requests[2].searchParams.get("offset")).toBe("1");
  expect(requests[2].searchParams.get("cityId")).toBe(CITY.id);
  await expectNoHorizontalOverflow(page);
});

test("authorized user opens the city directory from home and reports a public card", async ({
  page,
}) => {
  const directoryRequests: URL[] = [];
  const reportBodies: unknown[] = [];
  let reportAttempts = 0;

  await mockLoginAndShell(page);
  await mockCities(page);
  await page.route(/\/api\/v1\/public\/dogs(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    directoryRequests.push(url);
    await json(route, 200, { items: ALL_DOGS, total: ALL_DOGS.length, limit: 20, offset: 0 });
  });
  await page.route("**/api/v1/public/dogs/dog-public-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, BIM);
  });
  await page.route("**/api/v1/reports", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    reportAttempts += 1;
    reportBodies.push(route.request().postDataJSON());
    if (reportAttempts === 1) {
      await json(route, 409, {
        code: "report_already_exists",
        message: "You have already reported this publication",
      });
      return;
    }
    await json(route, 201, {
      id: "report-public-dog-1",
      targetType: "PUBLIC_DOG_CARD",
      targetId: "dog-public-1",
      reason: "PERSONAL_DATA",
      comment: "На карточке указаны личные данные владельца",
      status: "OPEN",
      createdAt: "2026-12-24T12:00:00Z",
    });
  });

  await page.goto("/login");
  await page.getByLabel("Email").fill(PROFILE.email);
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

  await openMainTab(page, "Главная");
  await expect(page).toHaveURL(/\/$/);
  await page.getByRole("link", { name: "Открыть каталог" }).click();
  await expect(page).toHaveURL(/\/dogs$/);

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Публичные карточки");
  await expect(page.getByRole("heading", { name: "Город каталога" })).toHaveCount(0);
  await expect(page.getByText("Найдено карточек: 2. Показано: 2.")).toBeVisible();
  await expect(
    page.locator(".place-toolbar").getByRole("link", { name: "Мои собаки", exact: true }),
  ).toHaveAttribute("href", "/dog");
  expect(directoryRequests.length).toBeGreaterThanOrEqual(1);
  for (const request of directoryRequests) {
    expect(request.searchParams.get("cityId")).toBe(CITY.id);
  }
  await expect(page.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);

  await page.getByRole("link", { name: "Бим", exact: true }).click();
  await expect(page).toHaveURL(/\/dogs\/dog-public-1$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Бим");
  await expect(page.getByRole("button", { name: "Пожаловаться" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти, чтобы пожаловаться" })).toHaveCount(0);

  await page.getByRole("button", { name: "Пожаловаться" }).click();
  await page.getByLabel("Причина жалобы").selectOption("PERSONAL_DATA");
  await page
    .getByLabel("Комментарий (необязательно)")
    .fill("На карточке указаны личные данные владельца");
  await page.getByRole("button", { name: "Отправить жалобу" }).click();
  await expect(
    page.getByText("Вы уже отправляли жалобу на эту публикацию."),
  ).toBeVisible();
  expect(reportBodies).toHaveLength(1);
  await expect(page.getByRole("button", { name: "Отправить жалобу" })).toBeEnabled();

  await page.getByRole("button", { name: "Отправить жалобу" }).click();
  await expect(
    page.getByText("Жалоба отправлена на проверку администратору."),
  ).toBeVisible();
  expect(reportBodies).toHaveLength(2);
  expect(reportBodies[1]).toEqual({
    targetType: "PUBLIC_DOG_CARD",
    targetId: "dog-public-1",
    reason: "PERSONAL_DATA",
    comment: "На карточке указаны личные данные владельца",
  });
  await expect(page.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});
