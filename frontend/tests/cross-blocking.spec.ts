import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-2 cross-section user-level blocking.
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
  id: "cross-blocks-e2e-user",
  email: "cross-blocks-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const OWN_REPORT = {
  id: "lost-own-1",
  reportType: "LOST",
  status: "ACTIVE",
  petName: "Мой Рекс",
  description: "Моё объявление: потерялся Рекс около парка, очень ласковый.",
  approximateArea: "Район парка",
  approxLat: null,
  approxLon: null,
  cityId: CITY.id,
  cityName: "Москва",
  dog: null,
  photo: null,
  createdAt: "2026-12-22T09:00:00Z",
  updatedAt: "2026-12-22T09:00:00Z",
  publishedAt: "2026-12-22T09:00:00Z",
  expiresAt: "2027-01-21T09:00:00Z",
  closedAt: null,
  extendedAt: null,
  moderatedAt: "2026-12-22T09:00:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const OTHER_REPORT = {
  ...OWN_REPORT,
  id: "lost-other-1",
  reportType: "FOUND",
  petName: "Найда",
  description: "Чужое объявление: найдена собака около метро, спокойная.",
  approximateArea: "Район метро",
  publishedAt: "2026-12-22T10:00:00Z",
  moderatedAt: "2026-12-22T10:00:00Z",
  createdAt: "2026-12-22T10:00:00Z",
  updatedAt: "2026-12-22T10:00:00Z",
};

const PLACE_ID = "place-block-1";
const REVIEW_OTHER = {
  id: "review-other-1",
  placeId: PLACE_ID,
  rating: 5,
  text: "Отличный парк для прогулок с собакой, всегда чисто.",
  moderationStatus: "PUBLISHED",
  createdAt: "2026-12-22T09:00:00Z",
  updatedAt: "2026-12-22T09:00:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const PLACE_DETAIL = {
  id: PLACE_ID,
  category: { id: "c0000000-0000-4000-8000-000000000001", slug: "park", name: "Парки" },
  name: "Тестовый парк для блокировки",
  address: "ул. Тестовая, 1",
  lat: 55.751,
  lon: 37.618,
  description: "Синтетическая карточка для проверки блокировки отзыва.",
  visitingRules: "Только на поводке",
  phone: null,
  website: null,
  openingHours: null,
  source: "USER_SUGGESTION",
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-20T09:00:00Z",
  attributes: [],
  createdAt: "2026-12-20T09:00:00Z",
  updatedAt: "2026-12-20T09:00:00Z",
};

const PLACE_SUMMARY = {
  id: PLACE_ID,
  category: PLACE_DETAIL.category,
  name: PLACE_DETAIL.name,
  address: PLACE_DETAIL.address,
  lat: PLACE_DETAIL.lat,
  lon: PLACE_DETAIL.lon,
  distanceMeters: 300,
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-20T09:00:00Z",
  attributes: [],
};

const DOG_CARD = {
  id: "dog-block-1",
  name: "Карди",
  breed: "Корги",
  sex: "MALE",
  ageMonths: 27,
  photo: null,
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

async function mockLoginAndShell(page: Page): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "cross-blocks-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
      profile: PROFILE,
    });
  });
  await page.route("**/api/v1/me", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, PROFILE);
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/reminders(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
}

async function signIn(page: Page): Promise<void> {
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

test("authorized user blocks a lost-pet author and the lost-pet feed reloads", async ({ page }) => {
  let blocked = false;
  const blockBodies: unknown[] = [];
  const feedRequests: URL[] = [];

  await mockLoginAndShell(page);
  await page.route(/\/api\/v1\/lost-pet-reports\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [OWN_REPORT]);
  });
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    feedRequests.push(url);
    const items = blocked ? [OWN_REPORT] : [OWN_REPORT, OTHER_REPORT];
    await json(route, 200, { items, total: items.length, limit: 10, offset: 0 });
  });
  await page.route("**/api/v1/blocks", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    blockBodies.push(route.request().postDataJSON());
    blocked = true;
    await json(route, 201, {
      id: "block-lost-1",
      targetType: "LOST_PET_REPORT",
      createdAt: "2026-12-24T12:00:00Z",
    });
  });

  await signIn(page);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  await page.getByRole("link", { name: "Открыть доску объявлений" }).click();
  await expect(page).toHaveURL(/\/lost-pets$/);

  const feedSection = page.getByRole("region", { name: "Активные объявления" });
  await expect(feedSection.getByText("Найдено объявлений: 2. Показано: 2.")).toBeVisible();
  const ownCard = feedSection.locator("article.lost-pet-card").filter({ hasText: OWN_REPORT.description });
  const otherCard = feedSection
    .locator("article.lost-pet-card")
    .filter({ hasText: OTHER_REPORT.description });
  await expect(otherCard).toBeVisible();
  await expect(ownCard.getByRole("button", { name: "Заблокировать автора" })).toHaveCount(0);
  await expect(ownCard.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);
  await expect(otherCard.getByRole("button", { name: "Заблокировать автора" })).toBeVisible();
  await expectNoHorizontalOverflow(page);

  await otherCard.getByRole("button", { name: "Заблокировать автора" }).click();
  const confirm = otherCard.getByRole("group", { name: "Подтверждение блокировки автора" });
  await expect(confirm).toContainText("Скрыть объявления этого автора из вашей ленты?");
  await confirm.getByRole("button", { name: "Заблокировать", exact: true }).click();

  await expect(
    page.getByText("Автор объявления заблокирован. Его объявления скрыты из вашей ленты."),
  ).toBeVisible();
  await expect(feedSection.getByText("Найдено объявлений: 1. Показано: 1.")).toBeVisible();
  await expect(feedSection.getByText(OTHER_REPORT.description)).toHaveCount(0);
  await expect(feedSection.getByText(OWN_REPORT.description)).toBeVisible();
  await expect(feedSection.getByRole("button", { name: "Заблокировать автора" })).toHaveCount(0);
  expect(blockBodies).toEqual([{ targetType: "LOST_PET_REPORT", targetId: OTHER_REPORT.id }]);
  expect(feedRequests.length).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);
});

test("authorized user blocks a place-review author and reviews reload without it", async ({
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

  let blocked = false;
  const blockBodies: unknown[] = [];
  let reviewRequests = 0;

  await mockLoginAndShell(page);
  await page.route("**/api/v1/places/categories", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [PLACE_DETAIL.category]);
  });
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      items: [PLACE_SUMMARY],
      total: 1,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(`**/api/v1/places/${PLACE_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, PLACE_DETAIL);
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/reviews/me$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 404, { code: "review_not_found", message: "Review not found" });
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/reviews(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    reviewRequests += 1;
    if (blocked) {
      await json(route, 200, { items: [], total: 0, averageRating: null, limit: 5, offset: 0 });
      return;
    }
    await json(route, 200, {
      items: [REVIEW_OTHER],
      total: 1,
      averageRating: 5,
      limit: 5,
      offset: 0,
    });
  });
  await page.route("**/api/v1/blocks", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    blockBodies.push(route.request().postDataJSON());
    blocked = true;
    await json(route, 201, {
      id: "block-review-1",
      targetType: "PLACE_REVIEW",
      createdAt: "2026-12-24T12:00:00Z",
    });
  });

  await signIn(page);
  await openMainTab(page, "Карта");
  await expect(page).toHaveURL(/\/map$/);
  await page.getByRole("button", { name: "Искать рядом", exact: true }).click();
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 1. Показано: 1.",
  );
  await page.getByRole("link", { name: `Подробнее: ${PLACE_SUMMARY.name}` }).click();
  await expect(page).toHaveURL(new RegExp(`/places/${PLACE_ID}$`));

  const reviewCard = page.locator("article.review-card").filter({ hasText: REVIEW_OTHER.text });
  await expect(reviewCard).toBeVisible();
  await expect(reviewCard.getByRole("button", { name: "Заблокировать автора" })).toBeVisible();
  await expect(reviewCard.getByRole("button", { name: "Пожаловаться" })).toBeVisible();
  await expectNoHorizontalOverflow(page);

  await reviewCard.getByRole("button", { name: "Заблокировать автора" }).click();
  const confirm = reviewCard.getByRole("group", { name: "Подтверждение блокировки автора" });
  await expect(confirm).toContainText("Скрыть отзывы этого автора?");
  await confirm.getByRole("button", { name: "Заблокировать", exact: true }).click();

  await expect(
    page.getByText("Автор отзыва заблокирован. Его отзывы скрыты из списка."),
  ).toBeVisible();
  await expect(page.getByRole("heading", { name: "Отзывов пока нет" })).toBeVisible();
  await expect(page.getByText(REVIEW_OTHER.text)).toHaveCount(0);
  expect(blockBodies).toEqual([{ targetType: "PLACE_REVIEW", targetId: REVIEW_OTHER.id }]);
  expect(reviewRequests).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);
});

test("authorized user blocks a public dog card owner and the card becomes hidden", async ({
  page,
}) => {
  const blockBodies: unknown[] = [];
  await mockLoginAndShell(page);
  await page.route(/\/api\/v1\/public\/dogs(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: [DOG_CARD], total: 1, limit: 20, offset: 0 });
  });
  await page.route("**/api/v1/public/dogs/dog-block-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, DOG_CARD);
  });
  await page.route("**/api/v1/blocks", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    blockBodies.push(route.request().postDataJSON());
    await json(route, 201, {
      id: "block-dog-1",
      targetType: "PUBLIC_DOG_CARD",
      createdAt: "2026-12-24T12:00:00Z",
    });
  });

  await signIn(page);
  await openMainTab(page, "Главная");
  await expect(page).toHaveURL(/\/$/);
  await page.getByRole("link", { name: "Открыть каталог" }).click();
  await expect(page).toHaveURL(/\/dogs$/);
  await page.getByRole("link", { name: "Карди", exact: true }).click();
  await expect(page).toHaveURL(/\/dogs\/dog-block-1$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Карди");

  const reportSection = page.getByRole("region", { name: "Жалоба на карточку" });
  await expect(reportSection.getByRole("button", { name: "Заблокировать автора" })).toBeVisible();
  await expect(reportSection.getByRole("button", { name: "Пожаловаться" })).toBeVisible();
  await reportSection.getByRole("button", { name: "Заблокировать автора" }).click();
  const confirm = reportSection.getByRole("group", { name: "Подтверждение блокировки автора" });
  await expect(confirm).toContainText("Скрыть публичные карточки этого владельца?");
  await confirm.getByRole("button", { name: "Заблокировать", exact: true }).click();

  await expect(page.getByRole("heading", { name: "Карточка скрыта" })).toBeVisible();
  await expect(
    page.getByText("Владелец карточки заблокирован. Его публичные карточки скрыты из каталога."),
  ).toBeVisible();
  await expect(
    page.getByRole("link", { name: "К публичным карточкам" }),
  ).toHaveAttribute("href", "/dogs");
  expect(blockBodies).toEqual([
    { targetType: "PUBLIC_DOG_CARD", targetId: DOG_CARD.id },
  ]);
  await expectNoHorizontalOverflow(page);
});

test("blocks page labels all cross-section block types", async ({ page }) => {
  await mockLoginAndShell(page);
  await page.route("**/api/v1/blocks", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [
      { id: "b-post", targetType: "COMMUNITY_POST", createdAt: "2026-12-24T12:00:00Z" },
      { id: "b-lost", targetType: "LOST_PET_REPORT", createdAt: "2026-12-24T11:00:00Z" },
      { id: "b-review", targetType: "PLACE_REVIEW", createdAt: "2026-12-24T10:00:00Z" },
      { id: "b-dog", targetType: "PUBLIC_DOG_CARD", createdAt: "2026-12-24T09:00:00Z" },
    ]);
  });

  await signIn(page);
  await expect(page.getByRole("link", { name: "Открыть блокировки" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть блокировки" }).click();
  await expect(page).toHaveURL(/\/blocks$/);
  await expect(page.getByText("Автор публикации в сообществе")).toBeVisible();
  await expect(page.getByText("Автор объявления о потеряшке")).toBeVisible();
  await expect(page.getByText("Автор отзыва о месте")).toBeVisible();
  await expect(page.getByText("Владелец публичной карточки собаки")).toBeVisible();
  await expect(page.locator("article.block-row")).toHaveCount(4);
  await expect(page.getByRole("button", { name: "Разблокировать" })).toHaveCount(4);
  await expectNoHorizontalOverflow(page);
});
