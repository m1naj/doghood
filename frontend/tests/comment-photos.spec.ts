import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-10 photos in community comments.
// None of these records are shipped or seeded in the application.
const PHOTO_DATA_URL =
  "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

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

const BASE_PROFILE = {
  id: "comment-photos-user",
  email: "comment-photos@example.com",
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

const TRUSTED_PROFILE = {
  ...BASE_PROFILE,
  id: "comment-photos-trusted",
  email: "comment-photos-trusted@example.com",
  trustedPublisher: true,
  trustedSource: "MANUAL",
};

const MODERATOR_PROFILE = {
  ...BASE_PROFILE,
  id: "comment-photos-moderator",
  email: "comment-photos-moderator@example.com",
  role: "MODERATOR",
};

const POST = {
  id: "comment-photos-post-1",
  body: "Публикация для фото в комментариях: вечерняя прогулка в парке.",
  photos: [],
  cityId: CITY.id,
  cityName: CITY.name,
  status: "PUBLISHED",
  createdAt: "2026-12-24T09:00:00Z",
  updatedAt: "2026-12-24T09:05:00Z",
  publishedAt: "2026-12-24T09:05:00Z",
  moderatedAt: "2026-12-24T09:05:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization,content-type",
  "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
};

const PNG_BYTES = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
  "base64",
);

function attachment(id: string, index: number): Record<string, unknown> {
  return {
    id,
    mimeType: "image/png",
    sizeBytes: PNG_BYTES.length,
    createdAt: `2026-12-24T11:0${index}:00Z`,
    downloadUrl: PHOTO_DATA_URL,
    downloadUrlExpiresAt: "2026-12-24T12:10:00Z",
  };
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

async function mockLoginAndMe(page: Page, profile: unknown): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "comment-photos-e2e-token",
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

async function mockCommunityBase(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: [POST], total: 1, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("regular user attaches photos to a pending comment, validates, retries and deletes a photo", async ({
  page,
}) => {
  await mockLoginAndMe(page, BASE_PROFILE);
  await mockCommunityBase(page);

  let myComments: Array<Record<string, unknown>> = [];
  const uploads: Array<{ commentId: string; filename: string; contentType: string }> = [];
  const deletedPhotoRequests: string[] = [];
  let failNextUpload = false;
  let failNextPhotoDelete = false;

  await page.route(/\/api\/v1\/community\/comments\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, myComments);
  });
  await page.route(/\/api\/v1\/community\/posts\/[^/]+\/comments(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as { body: string };
      const created = {
        id: "comment-photos-pending-1",
        postId: POST.id,
        body: body.body,
        photos: [],
        status: "NEEDS_REVIEW",
        createdAt: "2026-12-24T11:00:00Z",
        updatedAt: "2026-12-24T11:00:00Z",
        publishedAt: null,
        moderatedAt: null,
        rejectionReason: null,
        rejectionComment: null,
        autoPublished: false,
      };
      myComments = [created, ...myComments];
      await json(route, 201, created);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/community\/comments\/[^/]+\/photos$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const path = new URL(route.request().url()).pathname;
    const commentId = path.split("/").at(-2) ?? "";
    const raw = route.request().postDataBuffer()?.toString("latin1") ?? "";
    const filename = /filename="([^"]+)"/.exec(raw)?.[1] ?? "";
    const contentType = /Content-Type: ([^\r\n]+)/i.exec(raw)?.[1]?.trim() ?? "";
    uploads.push({ commentId, filename, contentType });
    if (failNextUpload) {
      failNextUpload = false;
      await json(route, 429, { code: "rate_limited", message: "Too many requests" });
      return;
    }
    const photo = attachment(`comment-photo-${uploads.length}`, uploads.length);
    await json(route, 201, photo);
  });
  await page.route(/\/api\/v1\/community\/comments\/[^/]+\/photos\/[^/]+$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "DELETE") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    deletedPhotoRequests.push(new URL(route.request().url()).pathname);
    if (failNextPhotoDelete) {
      failNextPhotoDelete = false;
      await json(route, 429, { code: "rate_limited", message: "Too many requests" });
      return;
    }
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await signIn(page);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  const postCard = page
    .getByRole("region", { name: "Лента города Москва" })
    .locator("article.post-card");
  await postCard.getByRole("button", { name: "Комментарии", exact: true }).click();
  const commentsPanel = postCard.getByRole("region", { name: "Комментарии к публикации" });
  await expect(
    commentsPanel.getByText("Комментариев пока нет. Напишите первый комментарий."),
  ).toBeVisible();

  const photoInput = commentsPanel.getByLabel("Прикрепить фото к комментарию");
  const bodyInput = commentsPanel.getByLabel("Комментарий", { exact: true });
  const submit = commentsPanel.getByRole("button", { name: "Отправить комментарий" });

  // Client-side validation: no more than 2 photos and no file over 10 MB.
  await photoInput.setInputFiles([
    { name: "one.png", mimeType: "image/png", buffer: PNG_BYTES },
    { name: "two.png", mimeType: "image/png", buffer: PNG_BYTES },
    { name: "three.png", mimeType: "image/png", buffer: PNG_BYTES },
  ]);
  await expect(
    commentsPanel.getByText("К комментарию можно приложить не больше 2 фото."),
  ).toBeVisible();
  await expect(commentsPanel.getByLabel("Выбранные фото к комментарию")).toHaveCount(0);

  await photoInput.setInputFiles([
    {
      name: "too-big.png",
      mimeType: "image/png",
      buffer: Buffer.alloc(10 * 1024 * 1024 + 1),
    },
  ]);
  await expect(
    commentsPanel.getByText(/Фото «too-big\.png» больше 10 МБ/),
  ).toBeVisible();
  await expect(commentsPanel.getByLabel("Выбранные фото к комментарию")).toHaveCount(0);

  // Two valid photos; the first upload hits a rate limit and is retried later.
  await photoInput.setInputFiles([
    { name: "walk-a.png", mimeType: "image/png", buffer: PNG_BYTES },
    { name: "walk-b.png", mimeType: "image/png", buffer: PNG_BYTES },
  ]);
  await expect(commentsPanel.getByText("Выбрано: 2.")).toBeVisible();
  const selectedList = commentsPanel.getByLabel("Выбранные фото к комментарию");
  await expect(selectedList).toContainText("walk-a.png");
  await expect(selectedList).toContainText("walk-b.png");

  await bodyInput.fill("Комментарий с двумя фото к прогулке.");
  failNextUpload = true;
  await submit.click();

  await expect(
    commentsPanel.getByText("Комментарий отправлен на модерацию. Он появится после проверки."),
  ).toBeVisible();
  await expect(
    commentsPanel.getByText(
      "Не удалось загрузить фото: 1 из 2. Комментарий уже создан — можно повторить загрузку.",
    ),
  ).toBeVisible();
  await expect(
    commentsPanel.getByText("walk-a.png: Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  expect(uploads).toEqual([
    { commentId: "comment-photos-pending-1", filename: "walk-a.png", contentType: "image/png" },
    { commentId: "comment-photos-pending-1", filename: "walk-b.png", contentType: "image/png" },
  ]);

  const mineSection = page.getByRole("region", { name: "Мои комментарии" });
  const mineCard = mineSection
    .locator("article.post-card--mine")
    .filter({ hasText: "Комментарий с двумя фото к прогулке." });
  await expect(mineCard).toBeVisible();
  await expect(mineCard.getByRole("img", { name: /Фото вашего комментария/ })).toHaveCount(1);
  await expect(mineCard.getByRole("button", { name: "Удалить фото 1" })).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Retry the failed photo; the already uploaded photo is not sent again.
  await commentsPanel.getByRole("button", { name: "Повторить загрузку фото" }).click();
  await expect(
    commentsPanel.getByText("Фото к комментарию загружено: 2 из 2."),
  ).toBeVisible();
  await expect(commentsPanel.getByRole("button", { name: "Повторить загрузку фото" })).toHaveCount(0);
  expect(uploads).toHaveLength(3);
  expect(uploads[2]).toEqual({
    commentId: "comment-photos-pending-1",
    filename: "walk-a.png",
    contentType: "image/png",
  });
  await expect(mineCard.getByRole("img", { name: /Фото вашего комментария/ })).toHaveCount(2);
  await expect(mineCard.getByRole("img", { name: "Фото вашего комментария 1" })).toBeVisible();
  await expect(mineCard.getByRole("img", { name: "Фото вашего комментария 2" })).toBeVisible();
  await expect(mineCard.getByRole("button", { name: "Удалить фото 2" })).toBeVisible();

  // Photo deletion error is localized and keeps both photos; retry removes one.
  failNextPhotoDelete = true;
  await mineCard.getByRole("button", { name: "Удалить фото 1" }).click();
  await expect(
    mineCard.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await expect(mineCard.getByRole("img", { name: /Фото вашего комментария/ })).toHaveCount(2);

  await mineCard.getByRole("button", { name: "Удалить фото 1" }).click();
  await expect(page.getByText("Фото комментария удалено.")).toBeVisible();
  await expect(mineCard.getByRole("img", { name: /Фото вашего комментария/ })).toHaveCount(1);
  await expect(mineCard.getByRole("button", { name: "Удалить фото 2" })).toHaveCount(0);
  expect(deletedPhotoRequests).toEqual([
    "/api/v1/community/comments/comment-photos-pending-1/photos/comment-photo-2",
    "/api/v1/community/comments/comment-photos-pending-1/photos/comment-photo-2",
  ]);
  await expectNoHorizontalOverflow(page);
});

test("trusted author publishes a comment with photos immediately and feed comments show photos", async ({
  page,
}) => {
  await mockLoginAndMe(page, TRUSTED_PROFILE);
  await mockCommunityBase(page);

  const otherComment = {
    id: "comment-photos-other-1",
    postId: POST.id,
    body: "Комментарий другого жителя с фото: вот наш маршрут.",
    photos: [attachment("other-comment-photo-1", 1)],
    status: "PUBLISHED",
    createdAt: "2026-12-24T10:00:00Z",
    updatedAt: "2026-12-24T10:00:00Z",
    publishedAt: "2026-12-24T10:00:00Z",
    moderatedAt: "2026-12-24T10:00:00Z",
    rejectionReason: null,
    rejectionComment: null,
    autoPublished: false,
  };
  let publicComments: Array<Record<string, unknown>> = [otherComment];
  let myComments: Array<Record<string, unknown>> = [];
  let uploadCount = 0;

  await page.route(/\/api\/v1\/community\/comments\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, myComments);
  });
  await page.route(/\/api\/v1\/community\/posts\/[^/]+\/comments(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, {
        items: publicComments,
        total: publicComments.length,
        limit: 10,
        offset: 0,
      });
      return;
    }
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as { body: string };
      const created = {
        id: "comment-photos-trusted-1",
        postId: POST.id,
        body: body.body,
        photos: [],
        status: "PUBLISHED",
        createdAt: "2026-12-24T12:00:00Z",
        updatedAt: "2026-12-24T12:00:00Z",
        publishedAt: "2026-12-24T12:00:00Z",
        moderatedAt: null,
        rejectionReason: null,
        rejectionComment: null,
        autoPublished: true,
      };
      publicComments = [...publicComments, created];
      myComments = [created, ...myComments];
      await json(route, 201, created);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/community\/comments\/[^/]+\/photos$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    uploadCount += 1;
    await json(route, 201, attachment(`trusted-comment-photo-${uploadCount}`, uploadCount));
  });

  await signIn(page, TRUSTED_PROFILE.email);
  await openMainTab(page, "Сообщество");
  const postCard = page
    .getByRole("region", { name: "Лента города Москва" })
    .locator("article.post-card");
  await postCard.getByRole("button", { name: "Комментарии", exact: true }).click();
  const commentsPanel = postCard.getByRole("region", { name: "Комментарии к публикации" });
  const otherItem = commentsPanel
    .locator("li.comment-item")
    .filter({ hasText: otherComment.body });
  await expect(otherItem.getByRole("img", { name: "Фото комментария 1" })).toBeVisible();
  await expect(
    commentsPanel.getByText("Вы доверенный автор: комментарий появится сразу."),
  ).toBeVisible();

  await commentsPanel
    .getByLabel("Комментарий", { exact: true })
    .fill("Доверенный комментарий с двумя фото.");
  await commentsPanel
    .getByLabel("Прикрепить фото к комментарию")
    .setInputFiles([
      { name: "trusted-a.png", mimeType: "image/png", buffer: PNG_BYTES },
      { name: "trusted-b.png", mimeType: "image/png", buffer: PNG_BYTES },
    ]);
  await commentsPanel.getByRole("button", { name: "Отправить комментарий" }).click();

  await expect(
    commentsPanel.getByText("Комментарий опубликован сразу — вы доверенный автор."),
  ).toBeVisible();
  await expect(
    commentsPanel.getByText("Фото к комментарию загружено: 2 из 2."),
  ).toBeVisible();
  await expect(commentsPanel.getByText("Комментариев: 2. Показано: 2.")).toBeVisible();
  const ownItem = commentsPanel
    .locator("li.comment-item")
    .filter({ hasText: "Доверенный комментарий с двумя фото." });
  await expect(ownItem).toContainText("Это ваш комментарий.");
  await expect(ownItem.getByRole("img", { name: /Фото комментария/ })).toHaveCount(2);
  await expect(ownItem.getByRole("img", { name: "Фото комментария 2" })).toBeVisible();
  expect(uploadCount).toBe(2);

  const mineSection = page.getByRole("region", { name: "Мои комментарии" });
  const mineCard = mineSection
    .locator("article.post-card--mine")
    .filter({ hasText: "Доверенный комментарий с двумя фото." });
  await expect(mineCard.getByRole("img", { name: /Фото вашего комментария/ })).toHaveCount(2);
  await expect(commentsPanel.getByLabel("Комментарий", { exact: true })).toHaveValue("");
  await expect(commentsPanel.getByLabel("Выбранные фото к комментарию")).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});

test("moderator queue previews community comment photos and omits the photo block when empty", async ({
  page,
}) => {
  const withPhotos = {
    id: "comment-photos-mod-1",
    postId: POST.id,
    postPreview: POST.body,
    body: "Комментарий на модерации с двумя фото.",
    photos: [attachment("mod-comment-photo-1", 1), attachment("mod-comment-photo-2", 2)],
  };
  const withoutPhotos = {
    id: "comment-photos-mod-2",
    postId: POST.id,
    postPreview: POST.body,
    body: "Комментарий на модерации без фото.",
    photos: [],
  };
  const pending = [withPhotos, withoutPhotos].map((comment, index) => ({
    type: "COMMUNITY_COMMENT" as const,
    id: comment.id,
    createdAt: `2026-12-24T11:0${index}:00Z`,
    place: null,
    review: null,
    lostPet: null,
    communityPost: null,
    communityComment: {
      commentId: comment.id,
      postId: comment.postId,
      postPreview: comment.postPreview,
      body: comment.body,
      photos: comment.photos,
    },
    slaDueAt: "2026-12-25T11:00:00Z",
    overdue: false,
  }));

  await mockLoginAndMe(page, MODERATOR_PROFILE);
  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const type = new URL(route.request().url()).searchParams.get("type");
    if (type !== null && type !== "COMMUNITY_COMMENT") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    await json(route, 200, { items: pending, total: pending.length, limit: 10, offset: 0 });
  });

  await signIn(page, MODERATOR_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);

  const cardWithPhotos = page
    .locator("article.moderation-card")
    .filter({ hasText: withPhotos.body });
  await expect(cardWithPhotos).toBeVisible();
  await expect(cardWithPhotos.getByRole("img", { name: "Фото комментария 1" })).toBeVisible();
  await expect(cardWithPhotos.getByRole("img", { name: "Фото комментария 2" })).toBeVisible();
  await expect(
    cardWithPhotos.getByText(
      "Фото комментария проверены антивирусом, EXIF/GPS и комментарии удалены.",
    ),
  ).toBeVisible();
  await expect(
    cardWithPhotos.getByText(
      "Одобрение опубликует комментарий под публикацией. До решения комментарий и его фото видны только автору; автор не раскрывается.",
    ),
  ).toBeVisible();

  const cardWithoutPhotos = page
    .locator("article.moderation-card")
    .filter({ hasText: withoutPhotos.body });
  await expect(cardWithoutPhotos).toBeVisible();
  await expect(cardWithoutPhotos.getByRole("img", { name: /Фото комментария/ })).toHaveCount(0);
  await expect(
    cardWithoutPhotos.getByText(/Фото комментария проверены антивирусом/),
  ).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});
