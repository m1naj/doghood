import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for place suggestions, reviews and moderation.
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

const OWNER_PROFILE = {
  id: "22222222-2222-4222-8222-222222222222",
  email: "moderation-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
};

const MODERATOR_PROFILE = {
  ...OWNER_PROFILE,
  id: "29999999-2222-4222-8222-222222222222",
  email: "moderator-e2e@example.com",
  role: "MODERATOR",
};

const PARKS = { id: "c0000000-0000-4000-8000-000000000001", slug: "park", name: "Парки" };
const CAFES = { id: "c0000000-0000-4000-8000-000000000003", slug: "cafe", name: "Кафе и рестораны" };
const CLINICS = {
  id: "c0000000-0000-4000-8000-000000000006",
  slug: "clinic",
  name: "Ветеринарные клиники",
};

const CATEGORIES = [PARKS, CAFES, CLINICS];

const MOCK_PLACE_ID = "e5000000-0000-4000-8000-0000000000a1";
const DEMO_PARK_ID = "d0000000-0000-4000-8000-000000000001";

const EXISTING_SUGGESTION = {
  id: "suggestion-mock-existing",
  placeId: "place-mock-rejected",
  status: "REJECTED",
  name: "Отклонённое место (мок)",
  category: PARKS,
  address: "ул. Отклонённая, 1",
  lat: 55.75,
  lon: 37.61,
  createdAt: "2026-12-19T09:00:00Z",
  updatedAt: "2026-12-20T09:00:00Z",
  moderatedAt: "2026-12-20T09:00:00Z",
  rejectionReason: "OFF_TOPIC",
  rejectionComment: "Не по теме города.",
};

const MOCK_PLACE_SUMMARY = {
  id: MOCK_PLACE_ID,
  category: CLINICS,
  name: "Тестовая клиника для отзывов (мок)",
  address: "Тестовый адрес для отзывов (мок), 1",
  lat: 55.765,
  lon: 37.645,
  distanceMeters: 420,
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-10T09:00:00Z",
  attributes: [],
};

const MOCK_PLACE_DETAIL = {
  ...MOCK_PLACE_SUMMARY,
  description: "Тестовое описание клиники (мок)",
  visitingRules: "Тестовые правила: только на поводке",
  phone: null,
  website: null,
  openingHours: null,
  source: "MODERATOR_IMPORT",
  createdAt: "2026-12-10T09:00:00Z",
  updatedAt: "2026-12-10T09:00:00Z",
};

const DEMO_PARK_SUMMARY = {
  id: DEMO_PARK_ID,
  category: PARKS,
  name: "Демо-парк «Зелёная аллея»",
  address: "Демо-адрес: Зелёная аллея, 1",
  lat: 55.7536,
  lon: 37.6215,
  distanceMeters: 340,
  verificationStatus: "USER_SUBMITTED",
  demo: true,
  lastVerifiedAt: null,
  attributes: [],
};

const DEMO_PARK_DETAIL = {
  ...DEMO_PARK_SUMMARY,
  description: "Демонстрационная карточка парка. Не является реальным местом.",
  visitingRules: "Демо-правила: выгул на поводке.",
  phone: null,
  website: null,
  openingHours: null,
  source: "DEMO_FIXTURE",
  createdAt: "2026-12-22T10:00:00Z",
  updatedAt: "2026-12-22T10:00:00Z",
};

const PUBLISHED_REVIEWS = {
  items: [
    {
      id: "review-mock-c",
      placeId: MOCK_PLACE_ID,
      rating: 3,
      text: "Третий тестовый отзыв: есть миска с водой, но мало места.",
      moderationStatus: "PUBLISHED",
      createdAt: "2026-12-18T12:00:00Z",
      updatedAt: "2026-12-19T10:00:00Z",
    },
    {
      id: "review-mock-a",
      placeId: MOCK_PLACE_ID,
      rating: 4,
      text: "Тестовый отзыв: место подходит для прогулок с собакой.",
      moderationStatus: "PUBLISHED",
      createdAt: "2026-12-16T12:00:00Z",
      updatedAt: "2026-12-17T10:00:00Z",
    },
  ],
  total: 2,
  averageRating: 3.5,
  limit: 5,
  offset: 0,
};

const SUGGESTION_ITEM = {
  type: "PLACE_SUGGESTION",
  id: "moderation-suggestion-mock-1",
  createdAt: "2026-12-21T10:00:00Z",
  slaDueAt: "2026-12-22T10:00:00Z",
  overdue: false,
  place: {
    placeId: "moderation-place-mock-1",
    category: CAFES,
    name: "Новое кафе у парка (мок)",
    address: "ул. Проверочная, 7",
    lat: 55.76,
    lon: 37.62,
    description: "Тестовое описание от пользователя",
    visitingRules: "Можно с собакой на террасе",
    phone: "+7 000 000-00-01",
    website: "https://example.test/place",
    openingHours: "10:00–22:00 (тест)",
  },
  review: null,
};

const REVIEW_ITEM = {
  type: "PLACE_REVIEW",
  id: "moderation-review-mock-1",
  createdAt: "2026-12-21T11:00:00Z",
  slaDueAt: "2026-12-22T11:00:00Z",
  overdue: false,
  place: null,
  review: {
    reviewId: "moderation-review-mock-1",
    placeId: MOCK_PLACE_ID,
    placeName: "Тестовая клиника для отзывов (мок)",
    rating: 4,
    text: "Проверяемый отзыв: удобный вход с собакой, но мало парковки.",
    createdAt: "2026-12-21T11:00:00Z",
  },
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
      token: "moderation-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile,
    });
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

async function installGeolocation(page: Page): Promise<void> {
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
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("owner proposes a place, validates the form and sees the moderation status", async ({
  page,
}) => {
  const suggestionBodies: Array<Record<string, unknown>> = [];

  await mockLogin(page, OWNER_PROFILE);
  await mockCategories(page);
  await page.route(/\/api\/v1\/places\/suggestions(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, [EXISTING_SUGGESTION]);
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as Record<string, unknown>;
      suggestionBodies.push(body);
      await json(route, 201, {
        id: "suggestion-mock-created",
        placeId: "place-mock-created",
        status: "PENDING",
        name: body.name,
        category: CAFES,
        address: body.address,
        lat: body.lat,
        lon: body.lon,
        createdAt: "2026-12-22T12:00:00Z",
        updatedAt: "2026-12-22T12:00:00Z",
        moderatedAt: null,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Карта");
  await expect(page).toHaveURL(/\/map$/);
  await page.getByRole("link", { name: "Предложить место" }).click();
  await expect(page).toHaveURL(/\/places\/suggest$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Предложить место");
  await expect(page.getByText("Мои предложения")).toBeVisible();

  // Existing statuses are shown honestly, including a rejected card.
  const rejectedCard = page.locator("article.suggestion-card").filter({
    hasText: "Отклонённое место (мок)",
  });
  await expect(rejectedCard).toContainText("Отклонено");
  await expect(rejectedCard).toContainText("Причина отклонения:");
  await expect(rejectedCard).toContainText("Не по теме");
  await expect(rejectedCard).toContainText("Не по теме города.");
  await expect(rejectedCard.getByLabel("Текст апелляции")).toBeVisible();

  // Client-side validation blocks empty/invalid forms without a request.
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(page.getByText("Укажите название места — минимум 2 символа.")).toBeVisible();
  expect(suggestionBodies).toHaveLength(0);

  await page.getByLabel("Название места").fill("Тестовое кафе (мок)");
  await page.getByLabel("Категория").selectOption("cafe");
  await page.getByLabel("Адрес").fill("ул. Тестовая, 5");
  await page.getByLabel("Широта").fill("55,8");
  await page.getByLabel("Долгота").fill("37,7");
  await page.getByLabel("Описание").fill("Тестовое описание нового места (мок)");
  await page.getByLabel("Правила посещения с собакой").fill("Можно с собакой на террасе");
  await page.getByLabel("Телефон").fill("+7 000 000-00-00");
  await page.getByLabel("Часы работы").fill("ежедневно 10:00–22:00");
  await page.getByLabel("Сайт").fill("ftp://bad");
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(
    page.getByText("Сайт должен начинаться с http:// или https:// и не содержать пробелов."),
  ).toBeVisible();
  expect(suggestionBodies).toHaveLength(0);

  await page.getByLabel("Сайт").fill("https://example.test/cafe");
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();

  await expect(
    page.getByText("Предложение отправлено на модерацию", { exact: true }),
  ).toBeVisible();
  expect(suggestionBodies).toHaveLength(1);
  expect(suggestionBodies[0]).toEqual({
    name: "Тестовое кафе (мок)",
    categorySlug: "cafe",
    address: "ул. Тестовая, 5",
    lat: 55.8,
    lon: 37.7,
    description: "Тестовое описание нового места (мок)",
    visitingRules: "Можно с собакой на террасе",
    phone: "+7 000 000-00-00",
    website: "https://example.test/cafe",
    openingHours: "ежедневно 10:00–22:00",
  });

  const createdCard = page.locator("article.suggestion-card").filter({
    hasText: "Тестовое кафе (мок)",
  });
  await expect(createdCard).toContainText("На модерации");
  await expect(createdCard).toContainText(
    "Карточка скрыта от других пользователей, пока модератор её не проверит.",
  );
  await expect(page.getByRole("link", { name: "Открыть опубликованную карточку" })).toHaveCount(0);
  await expect(page.getByLabel("Название места")).toHaveValue("");
  await expectNoHorizontalOverflow(page);
});

test("place detail shows published reviews, submits a review for moderation and disables demo reviews", async ({
  page,
}) => {
  await installGeolocation(page);
  await mockLogin(page, OWNER_PROFILE);
  await mockCategories(page);

  let nearbyCalls = 0;
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    nearbyCalls += 1;
    const items = nearbyCalls === 1 ? [MOCK_PLACE_SUMMARY] : [DEMO_PARK_SUMMARY];
    await json(route, 200, { items, total: items.length, limit: 10, offset: 0 });
  });
  await page.route(new RegExp(`/api/v1/places/${MOCK_PLACE_ID}$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, MOCK_PLACE_DETAIL);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(new RegExp(`/api/v1/places/${DEMO_PARK_ID}$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, DEMO_PARK_DETAIL);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  let reviewsCalls = 0;
  const reviewRequests: string[] = [];
  await page.route(
    new RegExp(`/api/v1/places/${MOCK_PLACE_ID}/reviews/me$`),
    async (route) => {
      if (await preflight(route)) return;
      reviewRequests.push(route.request().url());
      if (route.request().method() === "GET") {
        await json(route, 404, { code: "review_not_found", message: "Review not found" });
        return;
      }
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
    },
  );
  const reviewBodies: Array<Record<string, unknown>> = [];
  await page.route(
    new RegExp(`/api/v1/places/${MOCK_PLACE_ID}/reviews(\\?.*)?$`),
    async (route) => {
      if (await preflight(route)) return;
      reviewRequests.push(route.request().url());
      if (route.request().method() === "GET") {
        reviewsCalls += 1;
        if (reviewsCalls === 1) {
          await json(route, 500, { code: "internal_error", message: "Internal error" });
          return;
        }
        await json(route, 200, PUBLISHED_REVIEWS);
        return;
      }
      if (route.request().method() === "POST") {
        const body = route.request().postDataJSON() as Record<string, unknown>;
        reviewBodies.push(body);
        await json(route, 201, {
          id: "review-mock-own",
          placeId: MOCK_PLACE_ID,
          rating: body.rating,
          text: body.text,
          moderationStatus: "NEEDS_REVIEW",
          createdAt: "2026-12-22T12:30:00Z",
          updatedAt: "2026-12-22T12:30:00Z",
        });
        return;
      }
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
    },
  );

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Карта");
  await page.getByRole("button", { name: "Искать рядом", exact: true }).click();
  await page.getByRole("link", { name: `Подробнее: ${MOCK_PLACE_SUMMARY.name}` }).click();
  await expect(page).toHaveURL(new RegExp(`/places/${MOCK_PLACE_ID}$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(MOCK_PLACE_SUMMARY.name);

  // Reviews load failure is recoverable via retry.
  await expect(page.getByText("Не удалось загрузить отзывы")).toBeVisible();
  await page
    .getByRole("region", { name: "Отзывы" })
    .getByRole("button", { name: "Повторить" })
    .click();
  await expect(page.locator(".reviews-summary")).toHaveText(
    "Опубликовано отзывов: 2. Средняя оценка: 3,5 из 5 — только по опубликованным отзывам.",
  );
  await expect(
    page.getByText("Тестовый отзыв: место подходит для прогулок с собакой."),
  ).toBeVisible();
  await expect(
    page.getByText("Третий тестовый отзыв: есть миска с водой, но мало места."),
  ).toBeVisible();

  // Review form validation and submission.
  await page.getByRole("button", { name: "Отправить отзыв на модерацию" }).click();
  await expect(page.getByText("Выберите оценку от 1 до 5.")).toBeVisible();
  expect(reviewBodies).toHaveLength(0);

  await page.getByLabel("Оценка").selectOption("5");
  await page.getByLabel("Текст отзыва").fill("Коротко");
  await page.getByRole("button", { name: "Отправить отзыв на модерацию" }).click();
  await expect(page.getByText("Расскажите о месте: минимум 10 символов.")).toBeVisible();
  expect(reviewBodies).toHaveLength(0);

  const reviewText = "Отличное место для прогулки с собакой: есть миска с водой.";
  await page.getByLabel("Текст отзыва").fill(reviewText);
  await page.getByRole("button", { name: "Отправить отзыв на модерацию" }).click();
  await expect(
    page.getByText(
      "Отзыв отправлен на модерацию. Он появится в общем списке после проверки модератором.",
    ),
  ).toBeVisible();
  expect(reviewBodies).toEqual([{ rating: 5, text: reviewText }]);

  const ownReview = page.locator(".review-own .review-card--own");
  await expect(ownReview).toContainText("5 из 5");
  await expect(ownReview).toContainText("На модерации");
  await expect(ownReview).toContainText(reviewText);
  await expect(ownReview).toContainText(
    "Отзыв виден только вам, пока модератор его не проверит.",
  );
  await expect(page.getByRole("button", { name: "Отправить отзыв на модерацию" })).toHaveCount(0);
  await expect(page.locator(".reviews-summary")).toHaveText(
    "Опубликовано отзывов: 2. Средняя оценка: 3,5 из 5 — только по опубликованным отзывам.",
  );

  // Demo place detail never offers or loads reviews.
  await page.getByRole("link", { name: "К поиску мест" }).click();
  await expect(page).toHaveURL(/\/map$/);
  await page.getByRole("button", { name: "Искать рядом", exact: true }).click();
  await page
    .getByRole("link", { name: `Подробнее: ${DEMO_PARK_SUMMARY.name}` })
    .click();
  await expect(page).toHaveURL(new RegExp(`/places/${DEMO_PARK_ID}$`));
  await expect(page.getByText("Демо-место", { exact: true })).toBeVisible();
  await expect(page.getByText("Отзывы недоступны")).toBeVisible();
  await expect(
    page.getByText(/Оценивать его нельзя, отзывы о нём не публикуются/),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: "Отправить отзыв на модерацию" })).toHaveCount(0);
  expect(reviewRequests.some((url) => url.includes(DEMO_PARK_ID))).toBe(false);
  await expectNoHorizontalOverflow(page);
});

test("moderator approves a suggestion and rejects a review, with audit-safe error recovery", async ({
  page,
}) => {
  const queueRequests: URL[] = [];
  const decisionRequests: Array<{ url: string; method: string; body: unknown }> = [];
  let reviewRejectCalls = 0;

  await mockLogin(page, MODERATOR_PROFILE);
  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    queueRequests.push(new URL(route.request().url()));
    await json(route, 200, {
      items: [SUGGESTION_ITEM, REVIEW_ITEM],
      total: 2,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(
    new RegExp(`/api/v1/moderation/place-suggestions/${SUGGESTION_ITEM.id}/approve$`),
    async (route) => {
      if (await preflight(route)) return;
      decisionRequests.push({
        url: route.request().url(),
        method: route.request().method(),
        body: route.request().postData() ?? null,
      });
      await json(route, 200, {
        type: "PLACE_SUGGESTION",
        id: SUGGESTION_ITEM.id,
        status: "APPROVED",
        decidedAt: "2026-12-22T13:00:00Z",
      });
    },
  );
  await page.route(
    new RegExp(`/api/v1/moderation/reviews/${REVIEW_ITEM.id}/reject$`),
    async (route) => {
      if (await preflight(route)) return;
      decisionRequests.push({
        url: route.request().url(),
        method: route.request().method(),
        body: route.request().postData() ?? null,
      });
      reviewRejectCalls += 1;
      if (reviewRejectCalls === 1) {
        await json(route, 500, { code: "internal_error", message: "Internal error" });
        return;
      }
      await json(route, 200, {
        type: "PLACE_REVIEW",
        id: REVIEW_ITEM.id,
        status: "REJECTED",
        decidedAt: "2026-12-22T13:05:00Z",
      });
    },
  );

  await signIn(page, MODERATOR_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Модерация");
  await expect(page.locator(".moderation-summary")).toHaveText(
    "В очереди: 2. Показано: 2.",
  );
  expect(queueRequests.length).toBeGreaterThanOrEqual(1);
  for (const request of queueRequests) {
    expect(request.searchParams.get("type")).toBeNull();
    expect(request.searchParams.get("limit")).toBe("10");
    expect(request.searchParams.get("offset")).toBe("0");
  }

  const suggestionCard = page.locator("article.moderation-card").filter({
    hasText: SUGGESTION_ITEM.place.name,
  });
  await expect(suggestionCard).toContainText("Предложение места");
  await expect(suggestionCard).toContainText("Кафе и рестораны · ул. Проверочная, 7");
  await expect(suggestionCard).toContainText("Координаты: 55.76, 37.62");
  await expect(suggestionCard).toContainText("Тестовое описание от пользователя");
  await expect(suggestionCard).toContainText("Можно с собакой на террасе");
  await expect(suggestionCard).toContainText("+7 000 000-00-01");
  await expect(suggestionCard).toContainText("https://example.test/place");
  await expect(suggestionCard).toContainText("10:00–22:00 (тест)");

  const reviewCard = page.locator("article.moderation-card").filter({
    hasText: REVIEW_ITEM.review.text,
  });
  await expect(reviewCard).toContainText("Отзыв");
  await expect(reviewCard).toContainText(REVIEW_ITEM.review.placeName);
  await expect(reviewCard).toContainText("Оценка: 4 из 5");
  await expect(reviewCard).toContainText("Проверить до:");

  // Approve the place suggestion: card is removed and a confirmation is shown.
  await suggestionCard.getByRole("button", { name: "Одобрить и проверить" }).click();
  await expect(
    page.getByText("Предложение места одобрено и опубликовано как проверенное модератором."),
  ).toBeVisible();
  await expect(suggestionCard).toHaveCount(0);
  await expect(page.locator(".moderation-summary")).toHaveText(
    "В очереди: 1. Показано: 1.",
  );
  await expect(reviewCard).toBeVisible();

  // Reject requires a reason: the form opens, validates locally, then the first
  // server attempt fails and the retry succeeds with the same reason/comment.
  await reviewCard.getByRole("button", { name: "Отклонить" }).click();
  await reviewCard
    .getByLabel("Комментарий для автора (необязательно)")
    .fill("Реклама в отзыве");
  await reviewCard.getByRole("button", { name: "Подтвердить отклонение" }).click();
  await expect(reviewCard.getByText("Выберите причину отклонения.")).toBeVisible();
  expect(decisionRequests).toHaveLength(1);

  await reviewCard.getByLabel("Причина отклонения").selectOption("SPAM");
  await reviewCard.getByRole("button", { name: "Подтвердить отклонение" }).click();
  await expect(
    reviewCard.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  await expect(reviewCard).toBeVisible();
  await expect(page.getByText("Очередь пуста")).toHaveCount(0);

  await reviewCard.getByRole("button", { name: "Подтвердить отклонение" }).click();
  await expect(
    page.getByText("Отзыв отклонён и не показывается другим пользователям."),
  ).toBeVisible();
  await expect(reviewCard).toHaveCount(0);
  await expect(page.getByText("Очередь пуста")).toBeVisible();

  expect(decisionRequests.map((request) => request.method)).toEqual(["POST", "POST", "POST"]);
  expect(decisionRequests[0].url).toMatch(
    new RegExp(`/moderation/place-suggestions/${SUGGESTION_ITEM.id}/approve$`),
  );
  expect(decisionRequests[0].body).toBeNull();
  expect(decisionRequests[1].url).toMatch(new RegExp(`/moderation/reviews/${REVIEW_ITEM.id}/reject$`));
  expect(decisionRequests[2].url).toMatch(new RegExp(`/moderation/reviews/${REVIEW_ITEM.id}/reject$`));
  const expectedRejectBody = JSON.stringify({ reason: "SPAM", comment: "Реклама в отзыве" });
  expect(decisionRequests[1].body).toBe(expectedRejectBody);
  expect(decisionRequests[2].body).toBe(expectedRejectBody);
  await expectNoHorizontalOverflow(page);
});

test("suggest and moderation screens require an authenticated account", async ({
  page,
}) => {
  // Guest gates.
  await page.goto("/places/suggest");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Предложить место");
  await expect(page.getByText("Нужно войти в аккаунт")).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти" })).toBeVisible();

  await page.goto("/moderation");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Модерация");
  await expect(page.getByText("Нужно войти в аккаунт")).toBeVisible();

  // A regular owner sees no moderation entry point in the profile.
  await mockLogin(page, OWNER_PROFILE);
  await signIn(page, OWNER_PROFILE.email);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Профиль");
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toHaveCount(0);
});

test("moderator queue recovers from a load error and sends the selected type filter", async ({
  page,
}) => {
  const queueRequests: URL[] = [];
  let failQueue = true;

  await mockLogin(page, MODERATOR_PROFILE);
  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    queueRequests.push(new URL(route.request().url()));
    if (failQueue) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });

  await signIn(page, MODERATOR_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);

  await expect(page.getByText("Не удалось загрузить очередь")).toBeVisible();
  failQueue = false;
  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  expect(queueRequests.length).toBeGreaterThanOrEqual(1);
  expect(queueRequests[0].searchParams.get("type")).toBeNull();

  const requestsBeforeFilter = queueRequests.length;
  await page.getByLabel("Тип заявки").selectOption("PLACE_REVIEW");
  await expect.poll(() => queueRequests.length).toBeGreaterThan(requestsBeforeFilter);
  const last = queueRequests[queueRequests.length - 1];
  expect(last.searchParams.get("type")).toBe("PLACE_REVIEW");
  expect(last.searchParams.get("limit")).toBe("10");
  expect(last.searchParams.get("offset")).toBe("0");
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("moderator approves a lost-pet report and filters the queue by its type", async ({
  page,
}) => {
  const lostPetItem = {
    type: "LOST_PET_REPORT",
    id: "moderation-lost-pet-mock-1",
    createdAt: "2026-12-22T11:30:00Z",
    place: null,
    review: null,
    lostPet: {
      reportId: "moderation-lost-pet-mock-1",
      reportType: "LOST",
      petName: "Бим",
      description: "Потерялся у метро, очень ласковый, в красном ошейнике.",
      approximateArea: "Район Сокол, у парка",
      approxLat: 55.12,
      approxLon: 37.65,
      cityName: "Москва",
      photo: {
        id: "report-photo-moderation-1",
        mimeType: "image/jpeg",
        sizeBytes: 2048,
        createdAt: "2026-12-22T11:25:00Z",
        downloadUrl: "https://storage.example.test/quarantine-safe/photo.jpg?X-Amz-Expires=300",
        downloadUrlExpiresAt: "2026-12-22T11:35:00Z",
      },
    },
  };
  const queueRequests: URL[] = [];
  const decisions: string[] = [];
  let approved = false;

  await mockLogin(page, MODERATOR_PROFILE);
  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    queueRequests.push(url);
    const type = url.searchParams.get("type");
    if (approved || (type !== null && type !== "LOST_PET_REPORT")) {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    await json(route, 200, { items: [lostPetItem], total: 1, limit: 10, offset: 0 });
  });
  await page.route(
    new RegExp(`/api/v1/moderation/lost-pet-reports/${lostPetItem.id}/approve$`),
    async (route) => {
      if (await preflight(route)) return;
      decisions.push(`${route.request().method()} ${route.request().url()}`);
      approved = true;
      await json(route, 200, {
        type: "LOST_PET_REPORT",
        id: lostPetItem.id,
        status: "ACTIVE",
        decidedAt: "2026-12-22T14:00:00Z",
      });
    },
  );

  await signIn(page, MODERATOR_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);

  const card = page.locator("article.moderation-card").filter({
    hasText: lostPetItem.lostPet.description,
  });
  await expect(card).toBeVisible();
  await expect(card).toContainText("Объявление о потеряшке");
  await expect(card).toContainText("Бим");
  await expect(card).toContainText("Пропала собака · Москва");
  await expect(card).toContainText("Приблизительная зона: Район Сокол, у парка");
  await expect(card).toContainText("Координаты (округлены до ~1 км): 55.12, 37.65");
  await expect(card).toContainText(lostPetItem.lostPet.description);
  await expect(card.getByAltText("Фото из объявления: Бим")).toBeVisible();
  await expect(card).toContainText("проверено антивирусом, метаданные EXIF/GPS");

  await card.getByRole("button", { name: "Опубликовать объявление" }).click();
  await expect(
    page.getByText("Объявление о потеряшке опубликовано в ленте города."),
  ).toBeVisible();
  await expect(card).toHaveCount(0);
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  expect(decisions).toHaveLength(1);
  expect(decisions[0]).toBe(
    `POST http://localhost:8080/api/v1/moderation/lost-pet-reports/${lostPetItem.id}/approve`,
  );

  await page.getByLabel("Тип заявки").selectOption("LOST_PET_REPORT");
  await expect
    .poll(() => queueRequests.some((url) => url.searchParams.get("type") === "LOST_PET_REPORT"))
    .toBe(true);
  const last = queueRequests[queueRequests.length - 1];
  expect(last.searchParams.get("type")).toBe("LOST_PET_REPORT");
  expect(last.searchParams.get("limit")).toBe("10");
  await expect(page.getByText("Очередь пуста")).toBeVisible();
});

test("moderator publishes a community post and filters the queue by its type", async ({
  page,
}) => {
  const postItem = {
    type: "COMMUNITY_POST",
    id: "moderation-post-mock-1",
    createdAt: "2026-12-22T11:45:00Z",
    place: null,
    review: null,
    lostPet: null,
    communityPost: {
      postId: "moderation-post-mock-1",
      body: "Публикация для модерации: гуляем с собакой в парке Сокол по утрам.",
      cityName: "Москва",
      photos: [
        {
          id: "moderation-post-photo-1",
          mimeType: "image/png",
          sizeBytes: 68,
          createdAt: "2026-12-22T11:45:01Z",
          downloadUrl:
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
          downloadUrlExpiresAt: "2026-12-22T11:50:01Z",
        },
      ],
    },
  };
  const queueRequests: URL[] = [];
  const decisions: string[] = [];
  let approved = false;

  await mockLogin(page, MODERATOR_PROFILE);
  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    queueRequests.push(url);
    const type = url.searchParams.get("type");
    if (approved || (type !== null && type !== "COMMUNITY_POST")) {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    await json(route, 200, { items: [postItem], total: 1, limit: 10, offset: 0 });
  });
  await page.route(
    new RegExp(`/api/v1/moderation/community-posts/${postItem.id}/approve$`),
    async (route) => {
      if (await preflight(route)) return;
      decisions.push(`${route.request().method()} ${route.request().url()}`);
      approved = true;
      await json(route, 200, {
        type: "COMMUNITY_POST",
        id: postItem.id,
        status: "PUBLISHED",
        decidedAt: "2026-12-22T14:10:00Z",
      });
    },
  );

  await signIn(page, MODERATOR_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);

  const card = page.locator("article.moderation-card").filter({
    hasText: postItem.communityPost.body,
  });
  await expect(card).toBeVisible();
  await expect(card).toContainText("Публикация сообщества");
  await expect(card).toContainText("Публикация в ленте · Москва");
  await expect(card).toContainText("Публикация жителя города; автор не раскрывается.");
  await expect(card).toContainText(postItem.communityPost.body);
  await expect(card.getByRole("img", { name: "Фото публикации 1" })).toBeVisible();
  await expect(card).toContainText(
    "Фото проверены антивирусом, EXIF/GPS и комментарии удалены. До решения видны только автору и модераторам.",
  );
  await expect(card).toContainText(
    "Одобрение опубликует пост и его фото в ленте города. До решения публикация и фото видны только автору. Комментарии к публикации проходят отдельную проверку.",
  );

  await card.getByRole("button", { name: "Опубликовать пост" }).click();
  await expect(page.getByText("Публикация опубликована в ленте города.")).toBeVisible();
  await expect(card).toHaveCount(0);
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  expect(decisions).toEqual([
    `POST http://localhost:8080/api/v1/moderation/community-posts/${postItem.id}/approve`,
  ]);

  await page.getByLabel("Тип заявки").selectOption("COMMUNITY_POST");
  await expect
    .poll(() => queueRequests.some((url) => url.searchParams.get("type") === "COMMUNITY_POST"))
    .toBe(true);
  const last = queueRequests[queueRequests.length - 1];
  expect(last.searchParams.get("type")).toBe("COMMUNITY_POST");
  expect(last.searchParams.get("limit")).toBe("10");
  await expect(page.getByText("Очередь пуста")).toBeVisible();
});
