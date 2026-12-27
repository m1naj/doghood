import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for the city-local community feed. None of these
// records are shipped or seeded in the application.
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
  email: "community-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
};

const OWN_PUBLISHED = {
  id: "community-mock-own-published",
  body: "Моя опубликованная публикация: утренняя прогулка у пруда с собакой.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "PUBLISHED",
  createdAt: "2026-12-20T09:00:00Z",
  updatedAt: "2026-12-20T10:00:00Z",
  publishedAt: "2026-12-20T10:00:00Z",
  moderatedAt: "2026-12-20T10:00:00Z",
};

const OWN_PENDING = {
  id: "community-mock-own-pending",
  body: "Моя публикация на модерации: ищем компанию для прогулки в выходные.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "NEEDS_REVIEW",
  createdAt: "2026-12-22T09:00:00Z",
  updatedAt: "2026-12-22T09:00:00Z",
  publishedAt: null,
  moderatedAt: null,
};

const OWN_REJECTED = {
  id: "community-mock-own-rejected",
  body: "Моя отклонённая публикация: тестовый текст, который не прошёл модерацию.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "REJECTED",
  createdAt: "2026-12-21T09:00:00Z",
  updatedAt: "2026-12-21T10:00:00Z",
  publishedAt: null,
  moderatedAt: "2026-12-21T10:00:00Z",
  rejectionReason: "OFF_TOPIC",
  rejectionComment: "Не по теме города.",
};

const EXTRA_POSTS = Array.from({ length: 9 }, (_, index) => ({
  id: `community-mock-extra-${index + 1}`,
  body: `Тестовая публикация сообщества номер ${index + 1}: гуляем с собакой в парке.`,
  cityId: CITY.id,
  cityName: "Москва",
  status: "PUBLISHED",
  createdAt: `2026-12-19T${String(10 + index).padStart(2, "0")}:00:00Z`,
  updatedAt: `2026-12-19T${String(10 + index).padStart(2, "0")}:00:00Z`,
  publishedAt: `2026-12-19T${String(10 + index).padStart(2, "0")}:00:00Z`,
  moderatedAt: `2026-12-19T${String(10 + index).padStart(2, "0")}:00:00Z`,
}));

const LAST_POST = {
  id: "community-mock-last",
  body: "Последняя тестовая публикация сообщества: вечерняя прогулка в сквере.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "PUBLISHED",
  createdAt: "2026-12-18T10:00:00Z",
  updatedAt: "2026-12-18T10:00:00Z",
  publishedAt: "2026-12-18T10:00:00Z",
  moderatedAt: "2026-12-18T10:00:00Z",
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
      token: "community-e2e-token",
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

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("owner reads the local feed, loads more posts, sees own statuses and deletes own post", async ({
  page,
}) => {
  let visibleFeed: Array<Record<string, unknown>> = [OWN_PUBLISHED, ...EXTRA_POSTS, LAST_POST];
  let mineItems: Array<Record<string, unknown>> = [OWN_PUBLISHED, OWN_PENDING, OWN_REJECTED];
  const feedRequests: URL[] = [];
  const deleteRequests: string[] = [];

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    feedRequests.push(url);
    const limit = Number(url.searchParams.get("limit") ?? "20");
    const offset = Number(url.searchParams.get("offset") ?? "0");
    await json(route, 200, {
      items: visibleFeed.slice(offset, offset + limit),
      total: visibleFeed.length,
      limit,
      offset,
    });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, mineItems);
  });
  await page.route(/\/api\/v1\/community\/posts\/(?!mine$)[^/]+$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    const id = decodeURIComponent(url.pathname.split("/").at(-1) ?? "");
    if (route.request().method() !== "DELETE" || id !== OWN_PUBLISHED.id) {
      await json(route, 404, { code: "post_not_found", message: "Post not found" });
      return;
    }
    deleteRequests.push(url.pathname);
    visibleFeed = visibleFeed.filter((post) => post.id !== id);
    mineItems = mineItems.filter((post) => post.id !== id);
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Сообщество");
  await expect(
    page.getByText(
      /Публикации и комментарии появляются в ленте после проверки модератором, доверенные авторы публикуют сразу/,
    ),
  ).toBeVisible();
  await expect(page.getByRole("link", { name: "Написать пост" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Открыть доску объявлений" })).toBeVisible();

  const feedSection = page.getByRole("region", { name: "Лента города Москва" });
  const mineSection = page.getByRole("region", { name: "Мои публикации" });

  await expect(feedSection.locator(".community-summary")).toHaveText(
    "Опубликовано постов: 11. Показано: 10.",
  );
  const feedCards = feedSection.locator("article.post-card");
  await expect(feedCards).toHaveCount(10);

  const firstCard = feedCards.first();
  await expect(firstCard).toContainText("Пользователь Doghood");
  await expect(firstCard).toContainText(
    "Моя опубликованная публикация: утренняя прогулка у пруда с собакой.",
  );
  await expect(firstCard).toContainText("20 декабря 2026");
  await expect(feedSection.getByText(OWNER_PROFILE.email)).toHaveCount(0);
  await expect(feedSection.getByText("Последняя тестовая публикация")).toHaveCount(0);

  // Load more requests the next page using the fetched offset.
  await feedSection.getByRole("button", { name: "Показать ещё" }).click();
  await expect(feedCards).toHaveCount(11);
  await expect(
    feedSection.getByText("Последняя тестовая публикация сообщества: вечерняя прогулка в сквере."),
  ).toBeVisible();
  expect(feedRequests.some((url) => url.searchParams.get("offset") === "10")).toBe(true);
  await expect(feedSection.locator(".community-summary")).toHaveText(
    "Опубликовано постов: 11. Показано: 11.",
  );
  await expect(feedSection.getByRole("button", { name: "Показать ещё" })).toHaveCount(0);

  // Own posts show honest moderation statuses.
  const ownCards = mineSection.locator("article.post-card");
  await expect(ownCards).toHaveCount(3);
  const ownPublished = ownCards.filter({ hasText: "Моя опубликованная публикация" });
  // Published own posts start straight with the text: no "Опубликовано" badge
  // or status hint, and actions live in the three-dot menu.
  await expect(ownPublished).not.toContainText("Опубликовано");
  await expect(ownPublished.locator(".post-card__body")).toContainText(
    "Моя опубликованная публикация: утренняя прогулка у пруда с собакой.",
  );
  await expect(ownPublished.getByRole("button", { name: "Комментарии", exact: true })).toBeVisible();
  await expect(ownPublished.getByRole("button", { name: /Поддержать/ })).toBeVisible();
  await ownPublished.getByRole("button", { name: "Действия с публикацией" }).click();
  await expect(
    ownPublished.getByRole("menuitem", { name: "Удалить публикацию" }),
  ).toBeVisible();
  await expect(ownPublished.getByRole("menuitem", { name: "Пожаловаться" })).toHaveCount(0);
  await ownPublished.getByRole("button", { name: "Действия с публикацией" }).click();
  const ownPending = ownCards.filter({ hasText: "Моя публикация на модерации" });
  await expect(ownPending).toContainText("На модерации");
  await expect(ownPending).toContainText(
    "Видно только вам, пока модератор не проверит публикацию.",
  );
  const ownRejected = ownCards.filter({ hasText: "Моя отклонённая публикация" });
  await expect(ownRejected).toContainText("Отклонено");
  await expect(ownRejected).toContainText("Причина отклонения:");
  await expect(ownRejected).toContainText("Не по теме");
  await expect(ownRejected).toContainText("Не по теме города.");
  await expect(ownRejected.getByLabel("Текст апелляции")).toBeVisible();

  // Deleting a published own post from the three-dot menu removes it from both lists.
  await ownPublished.getByRole("button", { name: "Действия с публикацией" }).click();
  await ownPublished.getByRole("menuitem", { name: "Удалить публикацию" }).click();
  await expect(page.getByText("Публикация удалена.")).toBeVisible();
  expect(deleteRequests).toEqual([`/api/v1/community/posts/${OWN_PUBLISHED.id}`]);
  await expect(ownCards).toHaveCount(2);
  await expect(ownPublished).toHaveCount(0);
  await expect(
    feedSection.locator("article.post-card").filter({
      hasText: "Моя опубликованная публикация: утренняя прогулка у пруда с собакой.",
    }),
  ).toHaveCount(0);
  await expect(feedCards).toHaveCount(10);
  await expect(feedSection.locator(".community-summary")).toHaveText(
    "Опубликовано постов: 10. Показано: 10.",
  );
  await expect(feedSection.getByRole("button", { name: "Показать ещё" })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});

test("owner writes a community post with validation, server error recovery and pending success state", async ({
  page,
}) => {
  const createdBodies: Array<Record<string, unknown>> = [];
  let failNextCreate = true;

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as Record<string, unknown>;
      createdBodies.push(body);
      if (failNextCreate) {
        failNextCreate = false;
        await json(route, 500, { code: "internal_error", message: "Internal error" });
        return;
      }
      await json(route, 201, {
        id: "community-mock-created",
        body: body.body,
        photos: [],
        cityId: CITY.id,
        cityName: "Москва",
        status: "NEEDS_REVIEW",
        createdAt: "2026-12-22T12:00:00Z",
        updatedAt: "2026-12-22T12:00:00Z",
        publishedAt: null,
        moderatedAt: null,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  await page.getByRole("link", { name: "Написать пост" }).click();
  await expect(page).toHaveURL(/\/community\/new$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Написать пост");
  await expect(page.getByText(/К публикации можно приложить до 4 фото/)).toBeVisible();

  // Client-side validation blocks short/blank posts without a request.
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(page.getByText("Напишите текст публикации — минимум 10 символов.")).toBeVisible();
  expect(createdBodies).toHaveLength(0);

  await page.getByLabel("Текст публикации").fill("  коротко  ");
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(page.getByText("Напишите текст публикации — минимум 10 символов.")).toBeVisible();
  expect(createdBodies).toHaveLength(0);

  const postText = "Первая тестовая публикация: гуляем с собакой в парке Сокол.";
  await page.getByLabel("Текст публикации").fill(`  ${postText}  `);
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();

  // First save fails with a unified error; the form keeps the text for retry.
  await expect(page.getByText("Не удалось выполнить запрос. Попробуйте ещё раз.")).toBeVisible();
  expect(createdBodies).toHaveLength(1);
  await expect(page.getByLabel("Текст публикации")).toHaveValue(`  ${postText}  `);

  await page.getByRole("button", { name: "Отправить на модерацию" }).click();
  await expect(
    page.getByRole("heading", { name: "Публикация отправлена на модерацию" }),
  ).toBeVisible();
  await expect(
    page.getByText(/появится в ленте города Москва для всех его жителей/),
  ).toBeVisible();
  expect(createdBodies).toHaveLength(2);
  expect(createdBodies[0]).toEqual({ body: postText });
  expect(createdBodies[1]).toEqual({ body: postText });
  await expect(page.getByRole("link", { name: "Перейти к ленте" })).toBeVisible();

  // "Написать ещё" resets the form.
  await page.getByRole("button", { name: "Написать ещё" }).click();
  await expect(page.getByRole("heading", { name: "Новая публикация" })).toBeVisible();
  await expect(page.getByLabel("Текст публикации")).toHaveValue("");
  const resetPhotoInput = page.locator('input[type="file"]');
  await expect(resetPhotoInput).toHaveCount(1);
  await expect(resetPhotoInput).toHaveAttribute("multiple", "");
  await expectNoHorizontalOverflow(page);
});

test("guest can open the public community shell, while signed-in screens recover from load errors", async ({
  page,
}) => {
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [CITY]);
  });
  await page.goto("/community");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Сообщество");
  await expect(page.getByRole("link", { name: "Войти, чтобы написать" })).toHaveAttribute(
    "href",
    "/login",
  );
  await expect(page.getByRole("heading", { name: "Город ленты" })).toBeVisible();
  await expect(page.getByText("Выберите город", { exact: true })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Мои публикации" })).toHaveCount(0);
  await page.goto("/community/new");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Написать пост");
  await expect(page.getByText("Нужно войти в аккаунт")).toBeVisible();

  let failFeed = true;
  let failMine = true;

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    if (failFeed) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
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
    if (failMine) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 200, []);
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);

  const feedSection = page.getByRole("region", { name: "Лента города Москва" });
  const mineSection = page.getByRole("region", { name: "Мои публикации" });
  await expect(feedSection.getByText("Не удалось загрузить ленту")).toBeVisible();
  await expect(mineSection.getByText("Не удалось загрузить ваши публикации")).toBeVisible();

  failFeed = false;
  await feedSection.getByRole("button", { name: "Повторить" }).click();
  await expect(feedSection.getByText("В ленте пока нет публикаций")).toBeVisible();
  await expect(feedSection.getByRole("link", { name: "Написать первый пост" })).toBeVisible();

  failMine = false;
  await mineSection.getByRole("button", { name: "Повторить" }).click();
  await expect(mineSection.getByText("Вы ещё не писали в ленту")).toBeVisible();
  await mineSection.getByRole("link", { name: "Создать пост" }).click();
  await expect(page).toHaveURL(/\/community\/new$/);
  await expect(page.getByRole("heading", { name: "Новая публикация" })).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

const PHOTO_DATA_URL =
  "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

function attachment(id: string, index: number): Record<string, unknown> {
  return {
    id,
    mimeType: "image/png",
    sizeBytes: 68,
    createdAt: `2026-12-22T12:0${index}:00Z`,
    downloadUrl: PHOTO_DATA_URL,
    downloadUrlExpiresAt: "2026-12-22T12:10:00Z",
  };
}

test("owner attaches photos on post creation, validates count and retries a failed upload", async ({
  page,
}) => {
  const uploadBodies: string[] = [];
  const createdBodies: Array<Record<string, unknown>> = [];
  let failFirstPhoto = true;
  let uploaded = 0;

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as Record<string, unknown>;
      createdBodies.push(body);
      await json(route, 201, {
        id: "community-mock-photo-post",
        body: body.body,
        photos: [],
        cityId: CITY.id,
        cityName: "Москва",
        status: "NEEDS_REVIEW",
        createdAt: "2026-12-22T12:00:00Z",
        updatedAt: "2026-12-22T12:00:00Z",
        publishedAt: null,
        moderatedAt: null,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/community\/posts\/community-mock-photo-post\/photos$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataBuffer()?.toString("latin1") ?? "";
    uploadBodies.push(body);
    if (body.includes("one.jpg") && failFirstPhoto) {
      failFirstPhoto = false;
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    uploaded += 1;
    await json(route, 201, attachment(`community-photo-${uploaded}`, uploaded));
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await page.getByRole("link", { name: "Написать пост" }).click();
  await expect(page).toHaveURL(/\/community\/new$/);
  const photoInput = page.getByLabel("Прикрепить фото к публикации");
  await expect(photoInput).toBeAttached();
  await expect(page.locator(".photo-attach__button")).toBeVisible();
  await expect(photoInput).toHaveAttribute("multiple", "");

  // Client-side limit rejects more than four selected files before creating a post.
  await photoInput.setInputFiles(
    Array.from({ length: 5 }, (_, index) => ({
      name: `extra-${index + 1}.png`,
      mimeType: "image/png",
      buffer: Buffer.from([0x89, 0x50, 0x4e, 0x47]),
    })),
  );
  await expect(page.getByText("К публикации можно добавить не больше 4 фото.")).toBeVisible();
  expect(createdBodies).toHaveLength(0);

  await photoInput.setInputFiles([
    { name: "one.jpg", mimeType: "image/jpeg", buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]) },
    { name: "two.png", mimeType: "image/png", buffer: Buffer.from([0x89, 0x50, 0x4e, 0x47]) },
  ]);
  const selectedList = page.getByRole("list", { name: "Выбранные фото" });
  await expect(selectedList).toContainText("one.jpg");
  await expect(selectedList).toContainText("two.png");

  await page.getByLabel("Текст публикации").fill(
    "Публикация с двумя фотографиями: покажем парк и площадку для собак.",
  );
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();

  // The first photo fails once, the second succeeds; the created post stays visible for retry.
  await expect(
    page.getByRole("heading", { name: "Публикация отправлена на модерацию" }),
  ).toBeVisible();
  await expect(
    page.getByText("Не удалось загрузить фото: 1 из 2. Публикация уже создана — можно повторить загрузку."),
  ).toBeVisible();
  await expect(page.locator(".post-photo-failures")).toContainText(
    "one.jpg: Не удалось выполнить запрос. Попробуйте ещё раз.",
  );
  await expect(page.getByRole("img", { name: /Фото созданной публикации/ })).toHaveCount(1);
  expect(uploadBodies).toHaveLength(2);
  expect(uploadBodies[0]).toContain('filename="one.jpg"');
  expect(uploadBodies[1]).toContain('filename="two.png"');

  await page.getByRole("button", { name: "Повторить загрузку фото" }).click();
  await expect(page.getByText("Фото загружено: 2 из 2.")).toBeVisible();
  await expect(page.getByRole("img", { name: "Фото созданной публикации 1" })).toBeVisible();
  await expect(page.getByRole("img", { name: "Фото созданной публикации 2" })).toBeVisible();
  expect(uploadBodies).toHaveLength(3);
  expect(uploadBodies[2]).toContain('filename="one.jpg"');
  expect(createdBodies).toEqual([
    { body: "Публикация с двумя фотографиями: покажем парк и площадку для собак." },
  ]);
  await expect(page.getByRole("button", { name: "Повторить загрузку фото" })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});

test("feed and own posts show photos, and the owner deletes a photo with error recovery", async ({
  page,
}) => {
  const feedPost = {
    ...OWN_PUBLISHED,
    photos: [attachment("feed-photo-1", 1), attachment("feed-photo-2", 2)],
  };
  const pendingPost = {
    ...OWN_PENDING,
    photos: [attachment("pending-photo-1", 3)],
  };
  const deleteRequests: string[] = [];
  let failFirstDelete = true;

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: [feedPost], total: 1, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [feedPost, pendingPost]);
  });
  await page.route(/\/api\/v1\/community\/posts\/[^/]+\/photos\/[^/]+$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "DELETE") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    deleteRequests.push(route.request().url());
    if (failFirstDelete) {
      failFirstDelete = false;
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);

  const feedSection = page.getByRole("region", { name: "Лента города Москва" });
  const mineSection = page.getByRole("region", { name: "Мои публикации" });
  const feedArticle = feedSection.locator("article.post-card").filter({ hasText: OWN_PUBLISHED.body });
  await expect(feedArticle.getByRole("img", { name: "Фото к публикации 1" })).toBeVisible();
  await expect(feedArticle.getByRole("img", { name: "Фото к публикации 2" })).toBeVisible();

  const ownArticle = mineSection.locator("article.post-card").filter({ hasText: OWN_PUBLISHED.body });
  const pendingArticle = mineSection.locator("article.post-card").filter({ hasText: OWN_PENDING.body });
  await expect(ownArticle.getByRole("img", { name: /Фото вашей публикации/ })).toHaveCount(2);
  await expect(pendingArticle.getByRole("img", { name: "Фото вашей публикации 1" })).toBeVisible();

  // First delete fails with a localized error; retry removes it from own list and the feed.
  await ownArticle.getByRole("button", { name: "Удалить фото 1" }).click();
  await expect(
    ownArticle.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  await expect(ownArticle.getByRole("img", { name: /Фото вашей публикации/ })).toHaveCount(2);
  expect(deleteRequests).toEqual([
    "http://localhost:8080/api/v1/community/posts/community-mock-own-published/photos/feed-photo-1",
  ]);

  await ownArticle.getByRole("button", { name: "Удалить фото 1" }).click();
  await expect(page.getByText("Фото удалено.")).toBeVisible();
  await expect(ownArticle.getByRole("img", { name: /Фото вашей публикации/ })).toHaveCount(1);
  await expect(feedArticle.getByRole("img", { name: /Фото к публикации/ })).toHaveCount(1);
  await expect(feedArticle.getByRole("img", { name: "Фото к публикации 1" })).toBeVisible();
  await expect(pendingArticle.getByRole("img", { name: "Фото вашей публикации 1" })).toBeVisible();
  expect(deleteRequests).toEqual([
    "http://localhost:8080/api/v1/community/posts/community-mock-own-published/photos/feed-photo-1",
    "http://localhost:8080/api/v1/community/posts/community-mock-own-published/photos/feed-photo-1",
  ]);
  await expectNoHorizontalOverflow(page);
});
