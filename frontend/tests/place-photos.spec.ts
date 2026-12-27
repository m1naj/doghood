import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-13 moderated place photos.
// None of these records are shipped or seeded in the application.
const PHOTO_DATA_URL =
  "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";
const PNG_BYTES = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
  "base64",
);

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

const PLACE_ID = "e0000000-0000-4000-8000-000000000213";
const PLACE = {
  id: PLACE_ID,
  category: { id: "c0000000-0000-4000-8000-000000000001", slug: "park", name: "Парки" },
  name: "Парк фото-проверки (мок)",
  address: "Тестовый адрес (мок), 213",
  lat: 55.76,
  lon: 37.63,
  distanceMeters: 900,
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-01T10:00:00Z",
  description: "Синтетическая карточка места для проверки фото мест.",
  visitingRules: "Тестовые правила: только на поводке",
  phone: null,
  website: null,
  openingHours: null,
  source: "MODERATOR_IMPORT",
  attributes: [],
  createdAt: "2026-12-01T10:00:00Z",
  updatedAt: "2026-12-01T10:00:00Z",
};

const BASE_PROFILE = {
  id: "place-photos-e2e-user",
  email: "place-photos@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
  phone: null,
  phoneVerified: false,
  trustedPublisher: false,
  trustedSource: null,
};

const MODERATOR_PROFILE = {
  ...BASE_PROFILE,
  id: "place-photos-e2e-moderator",
  email: "place-photos-moderator@example.com",
  role: "MODERATOR",
};

function photo(id: string, status: "NEEDS_REVIEW" | "PUBLISHED" | "REJECTED", extra = {}) {
  return {
    id,
    placeId: PLACE_ID,
    mimeType: "image/png",
    sizeBytes: PNG_BYTES.length,
    downloadUrl: PHOTO_DATA_URL,
    downloadUrlExpiresAt: "2026-12-31T00:00:00Z",
    moderationStatus: status,
    createdAt: "2026-12-25T10:00:00Z",
    updatedAt: "2026-12-25T10:00:00Z",
    publishedAt: status === "PUBLISHED" ? "2026-12-25T10:05:00Z" : null,
    moderatedAt: status === "NEEDS_REVIEW" ? null : "2026-12-25T10:05:00Z",
    rejectionReason: status === "REJECTED" ? "SPAM" : null,
    rejectionComment: status === "REJECTED" ? "Фото не по теме места." : null,
    ...extra,
  };
}

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization,content-type",
  "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
};

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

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

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

async function mockLoginAndMe(page: Page, profile: unknown): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "place-photos-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
      profile,
    });
  });
  await page.route("**/api/v1/me", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, profile);
  });
}

async function signIn(page: Page, email = BASE_PROFILE.email): Promise<void> {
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
  const link = page.getByRole("link", { name: name === "Сообщество" ? /^(Сообщество|Лента)$/ : name, exact: name !== "Сообщество" });
  await link.focus();
  await page.keyboard.press("Enter");
}

async function mockPlaceApi(page: Page): Promise<void> {
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, PLACE);
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/reviews(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, averageRating: null, limit: 5, offset: 0 });
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/reviews/me$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 404, { code: "review_not_found", message: "Review not found" });
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/comments(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/places\/categories(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [PLACE.category]);
  });
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [PLACE], total: 1, limit: 10, offset: 0 });
  });
}

async function openPlaceFromMap(page: Page): Promise<void> {
  await openMainTab(page, "Карта");
  await expect(page).toHaveURL(/\/map$/);
  await page.getByRole("button", { name: "Искать в центре города Москва" }).click();
  await page.getByRole("link", { name: `Подробнее: ${PLACE.name}` }).click();
  await expect(page).toHaveURL(new RegExp(`/places/${PLACE_ID}$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(PLACE.name);
}

async function mockMine(page: Page, items: Array<Record<string, unknown>>): Promise<void> {
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/photos/mine$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, items);
  });
}

test("guest sees the place photo gallery with error retry and login hint, without upload controls", async ({
  page,
}) => {
  await mockPlaceApi(page);
  await mockMine(page, []);
  let failPhotos = true;
  let delayNext = false;
  let requests = 0;
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/photos(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    requests += 1;
    if (failPhotos) {
      await json(route, 429, { code: "rate_limited", message: "Too many requests" });
      return;
    }
    if (delayNext) {
      delayNext = false;
      await sleep(250);
    }
    const items = [photo("place-photo-public-1", "PUBLISHED")];
    await json(route, 200, { items, total: 1, limit: 12, offset: 0 });
  });

  await page.goto(`/places/${PLACE_ID}`);
  const section = page.getByRole("region", { name: "Фото места" });
  await expect(section.getByText("Слишком много запросов. Попробуйте чуть позже.")).toBeVisible();
  failPhotos = false;
  delayNext = true;
  await section.getByRole("button", { name: "Повторить" }).click();
  await expect(section.getByText("Загружаем фото места…")).toBeVisible();
  await expect(section.getByText("Опубликовано фото: 1. Показано: 1.")).toBeVisible();
  await expect(section.getByRole("img", { name: "Фото места 1" })).toBeVisible();
  await expect(section.getByRole("link", { name: "Войти" })).toHaveAttribute("href", "/login");
  await expect(section.getByLabel(/Фото места \(JPEG/)).toHaveCount(0);
  expect(requests).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);
});

test("signed-in user uploads a place photo with validation and error retry, then deletes it", async ({
  page,
}) => {
  await mockLoginAndMe(page, BASE_PROFILE);
  await mockPlaceApi(page);
  await mockMine(page, []);
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/photos(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, limit: 12, offset: 0 });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  let uploadCalls = 0;
  let failNextUpload = true;
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/photos$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    uploadCalls += 1;
    if (failNextUpload) {
      failNextUpload = false;
      await json(route, 429, { code: "rate_limited", message: "Too many requests" });
      return;
    }
    await json(route, 201, photo("place-photo-pending-1", "NEEDS_REVIEW"));
  });
  let deleteCalls = 0;
  let failNextDelete = true;
  await page.route(
    new RegExp(`/api/v1/places/${PLACE_ID}/photos/place-photo-pending-1$`),
    async (route) => {
      if (await preflight(route)) return;
      if (route.request().method() !== "DELETE") {
        await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
        return;
      }
      deleteCalls += 1;
      if (failNextDelete) {
        failNextDelete = false;
        await json(route, 429, { code: "rate_limited", message: "Too many requests" });
        return;
      }
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
    },
  );

  await signIn(page);
  await openPlaceFromMap(page);
  const section = page.getByRole("region", { name: "Фото места" });
  await expect(section.getByText("Фото места пока нет.", { exact: false })).toBeVisible();
  const input = section.getByLabel("Фото места (JPEG, PNG или WebP до 10 МБ)");

  // Oversized file is blocked client-side without a request.
  await input.setInputFiles({
    name: "too-big.png",
    mimeType: "image/png",
    buffer: Buffer.alloc(10 * 1024 * 1024 + 1),
  });
  await expect(section.getByText("Фото больше 10 МБ. Выберите файл меньше.")).toBeVisible();
  expect(uploadCalls).toBe(0);

  // First upload is rate-limited inline; retrying the same file succeeds.
  await input.setInputFiles({ name: "park.png", mimeType: "image/png", buffer: PNG_BYTES });
  await expect(
    section.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await input.setInputFiles({ name: "park.png", mimeType: "image/png", buffer: PNG_BYTES });
  await expect(
    section.getByText("Фото отправлено на модерацию. После проверки оно появится на карточке места."),
  ).toBeVisible();
  expect(uploadCalls).toBe(2);
  const ownCard = section.locator("article.place-photo-mine");
  await expect(ownCard).toHaveCount(1);
  await expect(ownCard).toContainText("На модерации");
  await expect(ownCard).toContainText("Видно только вам, пока модератор не проверит фото.");
  await expect(ownCard.getByRole("img", { name: "Ваше фото места 1" })).toBeVisible();
  await expect(section.getByText("Фото места пока нет.", { exact: false })).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Delete error is inline; retry removes the photo card.
  await ownCard.getByRole("button", { name: "Удалить фото" }).click();
  await expect(ownCard.getByText("Слишком много запросов. Попробуйте чуть позже.")).toBeVisible();
  await expect(ownCard).toHaveCount(1);
  await ownCard.getByRole("button", { name: "Удалить фото" }).click();
  await expect(section.getByText("Фото места удалено.")).toBeVisible();
  await expect(section.locator("article.place-photo-mine")).toHaveCount(0);
  expect(deleteCalls).toBe(2);
  await expectNoHorizontalOverflow(page);
});

test("signed-in user sees a rejected place photo, its reason and submits an appeal", async ({
  page,
}) => {
  const rejected = photo("place-photo-rejected-1", "REJECTED");
  let appealRequest: unknown = null;
  await mockLoginAndMe(page, BASE_PROFILE);
  await mockPlaceApi(page);
  await mockMine(page, [rejected]);
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/photos(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 12, offset: 0 });
  });
  await page.route("**/api/v1/appeals", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, []);
      return;
    }
    const body = route.request().postDataJSON() as { targetType: string; targetId: string; text: string };
    appealRequest = body;
    await json(route, 201, {
      id: "place-photo-appeal-1",
      targetType: body.targetType,
      targetId: body.targetId,
      status: "SUBMITTED",
      text: body.text,
      createdAt: "2026-12-25T12:00:00Z",
      decidedAt: null,
      decisionNote: null,
    });
  });

  await signIn(page);
  await openPlaceFromMap(page);
  const section = page.getByRole("region", { name: "Фото места" });
  const ownCard = section.locator("article.place-photo-mine");
  await expect(ownCard).toHaveCount(1);
  await expect(ownCard).toContainText("Отклонено");
  await expect(ownCard).toContainText("Причина отклонения: Спам или реклама");
  await expect(ownCard).toContainText("Комментарий модератора: Фото не по теме места.");
  await ownCard
    .getByLabel("Текст апелляции")
    .fill("Фото сделано у входа в парк, прошу пересмотреть решение модератора.");
  await ownCard.getByRole("button", { name: "Подать апелляцию" }).click();
  await expect(ownCard.getByText("На рассмотрении")).toBeVisible();
  await expect(ownCard).toContainText("Апелляцию рассматривает администратор.");
  expect(appealRequest).toEqual({
    targetType: "PLACE_PHOTO",
    targetId: "place-photo-rejected-1",
    text: "Фото сделано у входа в парк, прошу пересмотреть решение модератора.",
  });
  await expectNoHorizontalOverflow(page);
});

test("moderator sees a place photo in the queue and approves it", async ({ page }) => {
  const pending = photo("place-photo-mod-1", "NEEDS_REVIEW");
  let pendingItems = [
    {
      type: "PLACE_PHOTO" as const,
      id: pending.id,
      createdAt: "2026-12-25T10:00:00Z",
      place: null,
      review: null,
      lostPet: null,
      communityPost: null,
      communityComment: null,
      placeComment: null,
      placePhoto: {
        photoId: pending.id,
        placeId: PLACE_ID,
        placeName: PLACE.name,
        photo: pending,
      },
      slaDueAt: "2026-12-26T10:00:00Z",
      overdue: false,
    },
  ];
  let approvePath: string | null = null;
  await mockLoginAndMe(page, MODERATOR_PROFILE);
  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const type = new URL(route.request().url()).searchParams.get("type");
    if (type !== null && type !== "PLACE_PHOTO") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    await json(route, 200, {
      items: pendingItems,
      total: pendingItems.length,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(/\/api\/v1\/moderation\/place-photos\/[^/]+\/approve$/, async (route) => {
    if (await preflight(route)) return;
    approvePath = new URL(route.request().url()).pathname;
    pendingItems = [];
    await json(route, 200, {
      type: "PLACE_PHOTO",
      id: pending.id,
      status: "PUBLISHED",
      decidedAt: "2026-12-25T12:10:00Z",
    });
  });

  await signIn(page, MODERATOR_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);
  const card = page.locator("article.moderation-card").filter({ hasText: PLACE.name });
  await expect(card).toBeVisible();
  await expect(card).toContainText("Фото места");
  await expect(card).toContainText("Фото к карточке места; автор не раскрывается.");
  await expect(card.getByRole("img", { name: "Фото места 1" })).toBeVisible();
  await expect(card).toContainText("Одобрение опубликует фото на карточке места.");
  await expectNoHorizontalOverflow(page);
  await card.getByRole("button", { name: "Опубликовать фото" }).click();
  await expect(page.getByText("Фото места опубликовано на карточке места.")).toBeVisible();
  await expect(card).toHaveCount(0);
  expect(approvePath).toBe(`/api/v1/moderation/place-photos/${pending.id}/approve`);
  await page.getByLabel("Тип заявки").selectOption("PLACE_PHOTO");
  await expect(page.getByText("Очередь пуста")).toBeVisible();
});
