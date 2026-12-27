import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-6 comments on place cards. None of these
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

const PLACE_ID = "e0000000-0000-4000-8000-000000000026";

const BASE_PROFILE = {
  id: "place-comments-e2e-user",
  email: "place-comments-e2e@example.com",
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
  id: "place-comments-e2e-trusted",
  email: "place-comments-trusted@example.com",
  trustedPublisher: true,
  trustedSource: "MANUAL",
};

const MODERATOR_PROFILE = {
  ...BASE_PROFILE,
  id: "place-comments-e2e-moderator",
  email: "place-comments-moderator@example.com",
  role: "MODERATOR",
};

const PLACE = {
  id: PLACE_ID,
  category: { id: "c0000000-0000-4000-8000-000000000001", slug: "park", name: "Парки" },
  name: "Парк для комментариев (мок)",
  address: "Тестовый адрес (мок), 26",
  lat: 55.76,
  lon: 37.63,
  distanceMeters: 1200,
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-01T10:00:00Z",
  description: "Синтетическая карточка места для проверки комментариев.",
  visitingRules: "Тестовые правила: только на поводке",
  phone: null,
  website: null,
  openingHours: null,
  source: "MODERATOR_IMPORT",
  attributes: [],
  createdAt: "2026-12-01T10:00:00Z",
  updatedAt: "2026-12-01T10:00:00Z",
};

const OTHER_COMMENT = {
  id: "place-comments-mock-other-1",
  placeId: PLACE_ID,
  body: "Комментарий другого жителя: у входа есть удобная парковка.",
  moderationStatus: "PUBLISHED",
  createdAt: "2026-12-25T10:00:00Z",
  updatedAt: "2026-12-25T10:00:00Z",
  publishedAt: "2026-12-25T10:05:00Z",
  moderatedAt: "2026-12-25T10:05:00Z",
  rejectionReason: null,
  rejectionComment: null,
  autoPublished: false,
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

async function mockLoginAndMe(page: Page, profile: unknown): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "place-comments-e2e-token",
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

async function openMainTab(page: Page, name: string): Promise<void> {
  const link = page.getByRole("link", { name: name === "Сообщество" ? /^(Сообщество|Лента)$/ : name, exact: name !== "Сообщество" });
  await link.focus();
  await page.keyboard.press("Enter");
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

async function mockPlacePage(page: Page): Promise<void> {
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, PLACE);
  });
  await page.route(
    new RegExp(`/api/v1/places/${PLACE_ID}/reviews(\\?.*)?$`),
    async (route) => {
      if (await preflight(route)) return;
      if (route.request().method() !== "GET") {
        await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
        return;
      }
      await json(route, 200, { items: [], total: 0, averageRating: null, limit: 5, offset: 0 });
    },
  );
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/reviews/me$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 404, { code: "review_not_found", message: "Review not found" });
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
}

async function mockMapForPlace(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/places\/categories(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [PLACE.category]);
  });
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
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

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

test("regular user comments on a place with moderation, error state, own status and delete", async ({
  page,
}) => {
  await mockLoginAndMe(page, BASE_PROFILE);
  await mockPlacePage(page);
  await mockMapForPlace(page);

  let publicComments: Array<Record<string, unknown>> = [];
  let myComments: Array<Record<string, unknown>> = [];
  let failNextPost = false;
  const postedBodies: unknown[] = [];
  const deletedIds: string[] = [];

  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/comments/mine$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, myComments);
  });
  await page.route(
    new RegExp(`/api/v1/places/${PLACE_ID}/comments(\\?.*)?$`),
    async (route) => {
      if (await preflight(route)) return;
      if (route.request().method() === "GET") {
        await sleep(1200);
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
        postedBodies.push(body);
        if (failNextPost) {
          failNextPost = false;
          await json(route, 429, { code: "rate_limited", message: "Too many requests" });
          return;
        }
        const created = {
          id: `place-comments-mock-pending-${myComments.length + 1}`,
          placeId: PLACE_ID,
          body: body.body,
          moderationStatus: "NEEDS_REVIEW",
          createdAt: "2026-12-25T11:00:00Z",
          updatedAt: "2026-12-25T11:00:00Z",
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
    },
  );
  await page.route(/\/api\/v1\/places\/comments\/[^/]+$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "DELETE") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const id = new URL(route.request().url()).pathname.split("/").at(-1) ?? "";
    deletedIds.push(id);
    myComments = myComments.filter((item) => item.id !== id);
    publicComments = publicComments.filter((item) => item.id !== id);
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await signIn(page);
  await openPlaceFromMap(page);
  const section = page.getByRole("region", { name: "Комментарии к месту" });
  await expect(section).toBeVisible();
  await expect(section.getByText("Загружаем комментарии…")).toBeVisible();
  await expect(
    section.getByText("Комментариев пока нет. Напишите первый комментарий."),
  ).toBeVisible();
  await expect(section.getByText("Вы ещё не комментировали это место.")).toBeVisible();

  const submit = section.getByRole("button", { name: "Отправить комментарий" });
  await expect(submit).toBeDisabled();
  await section.getByLabel("Комментарий", { exact: true }).fill("Мой комментарий о месте: удобно гулять.");
  await expect(submit).toBeEnabled();
  await expect(
    section.getByText("Комментарий появится после проверки модератором."),
  ).toBeVisible();
  await submit.click();

  await expect(
    section.getByText("Комментарий отправлен на модерацию. Он появится в списке после проверки."),
  ).toBeVisible();
  await expect(section.getByLabel("Комментарий", { exact: true })).toHaveValue("");
  await expect(
    section.getByText("Комментариев пока нет. Напишите первый комментарий."),
  ).toBeVisible();
  expect(postedBodies).toEqual([{ body: "Мой комментарий о месте: удобно гулять." }]);

  const ownSection = section.locator(".place-comments__mine");
  const ownCard = ownSection.locator("article.post-card--mine");
  await expect(ownCard).toHaveCount(1);
  await expect(ownCard).toContainText("На модерации");
  await expect(ownCard).toContainText("Мой комментарий о месте: удобно гулять.");
  await expect(ownCard).toContainText(
    "Видно только вам, пока модератор не проверит комментарий.",
  );
  await expectNoHorizontalOverflow(page);

  // Server error on submit keeps the text and shows the localized error.
  await section
    .getByLabel("Комментарий", { exact: true })
    .fill("Комментарий, который сначала упрётся в лимит.");
  failNextPost = true;
  await submit.click();
  await expect(
    section.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await expect(section.getByLabel("Комментарий", { exact: true })).toHaveValue(
    "Комментарий, который сначала упрётся в лимит.",
  );
  await expect(submit).toBeEnabled();
  await submit.click();
  await expect(
    section.getByText("Комментарий отправлен на модерацию. Он появится в списке после проверки."),
  ).toBeVisible();
  await expect(ownCard).toHaveCount(2);

  const newestCard = ownSection
    .locator("article.post-card--mine")
    .filter({ hasText: "Комментарий, который сначала упрётся в лимит." });
  await newestCard.getByRole("button", { name: "Удалить комментарий" }).click();
  await expect(section.getByText("Комментарий удалён.")).toBeVisible();
  await expect(newestCard).toHaveCount(0);
  expect(deletedIds).toHaveLength(1);

  await ownSection
    .locator("article.post-card--mine")
    .getByRole("button", { name: "Удалить комментарий" })
    .click();
  await expect(section.getByText("Вы ещё не комментировали это место.")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("trusted author publishes a place comment immediately and can block another commenter", async ({
  page,
}) => {
  await mockLoginAndMe(page, TRUSTED_PROFILE);
  await mockPlacePage(page);
  await mockMapForPlace(page);

  let publicComments: Array<Record<string, unknown>> = [{ ...OTHER_COMMENT }];
  let myComments: Array<Record<string, unknown>> = [];
  const blockRequests: unknown[] = [];

  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/comments/mine$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, myComments);
  });
  await page.route(
    new RegExp(`/api/v1/places/${PLACE_ID}/comments(\\?.*)?$`),
    async (route) => {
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
          id: "place-comments-mock-trusted-1",
          placeId: PLACE_ID,
          body: body.body,
          moderationStatus: "PUBLISHED",
          createdAt: "2026-12-25T12:00:00Z",
          updatedAt: "2026-12-25T12:00:00Z",
          publishedAt: "2026-12-25T12:00:00Z",
          moderatedAt: null,
          rejectionReason: null,
          rejectionComment: null,
          autoPublished: true,
        };
        publicComments = [created, ...publicComments];
        myComments = [created, ...myComments];
        await json(route, 201, created);
        return;
      }
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
    },
  );
  await page.route("**/api/v1/blocks", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as { targetType: string; targetId: string };
    blockRequests.push(body);
    publicComments = publicComments.filter((item) => item.id !== body.targetId);
    await json(route, 201, {
      id: "place-comments-mock-block-1",
      targetType: body.targetType,
      createdAt: "2026-12-25T12:05:00Z",
    });
  });

  await signIn(page, TRUSTED_PROFILE.email);
  await openPlaceFromMap(page);
  const section = page.getByRole("region", { name: "Комментарии к месту" });
  await expect(section.getByText("Комментариев: 1. Показано: 1.")).toBeVisible();

  const otherItem = section
    .locator("li.comment-item")
    .filter({ hasText: OTHER_COMMENT.body });
  await expect(otherItem.getByRole("button", { name: "Пожаловаться" })).toBeVisible();
  await expect(
    section.getByText("Вы доверенный автор: комментарий появится сразу."),
  ).toBeVisible();

  await section
    .getByLabel("Комментарий", { exact: true })
    .fill("Доверенный автор: комментарий к месту виден сразу.");
  await section.getByRole("button", { name: "Отправить комментарий" }).click();
  await expect(
    section.getByText("Комментарий опубликован сразу — вы доверенный автор."),
  ).toBeVisible();
  await expect(section.getByText("Комментариев: 2. Показано: 2.")).toBeVisible();
  const ownItem = section
    .locator("li.comment-item")
    .filter({ hasText: "Доверенный автор: комментарий к месту виден сразу." });
  await expect(ownItem).toContainText("Это ваш комментарий.");
  await expect(ownItem.getByRole("button", { name: "Заблокировать автора" })).toHaveCount(0);
  await expect(ownItem.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);

  await otherItem.getByRole("button", { name: "Заблокировать автора" }).click();
  await expect(otherItem.getByText(/Скрыть комментарии этого автора\?/)).toBeVisible();
  await otherItem.getByRole("button", { name: "Заблокировать", exact: true }).click();
  await expect(
    section.getByText("Автор комментария заблокирован. Его комментарии скрыты."),
  ).toBeVisible();
  expect(blockRequests).toEqual([
    { targetType: "PLACE_COMMENT", targetId: OTHER_COMMENT.id },
  ]);
  await expect(section.getByText("Комментариев: 1. Показано: 1.")).toBeVisible();
  await expect(section.getByText(OTHER_COMMENT.body)).toHaveCount(0);
  await expect(
    section
      .locator("li.comment-item")
      .filter({ hasText: "Доверенный автор: комментарий к месту виден сразу." }),
  ).toHaveCount(1);
  await expectNoHorizontalOverflow(page);
});

test("guest sees read-only place comments with a login hint and no form", async ({ page }) => {
  await mockPlacePage(page);
  const secondComment = {
    ...OTHER_COMMENT,
    id: "place-comments-mock-other-2",
    body: "Второй комментарий: по выходным здесь много собак.",
    createdAt: "2026-12-25T09:00:00Z",
    publishedAt: "2026-12-25T09:05:00Z",
    moderatedAt: "2026-12-25T09:05:00Z",
  };
  await page.route(
    new RegExp(`/api/v1/places/${PLACE_ID}/comments(\\?.*)?$`),
    async (route) => {
      if (await preflight(route)) return;
      if (route.request().method() !== "GET") {
        await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
        return;
      }
      await json(route, 200, {
        items: [OTHER_COMMENT, secondComment],
        total: 2,
        limit: 10,
        offset: 0,
      });
    },
  );

  await page.goto(`/places/${PLACE_ID}`);
  const section = page.getByRole("region", { name: "Комментарии к месту" });
  await expect(section).toBeVisible();
  await expect(section.getByText("Комментариев: 2. Показано: 2.")).toBeVisible();
  await expect(section.getByText(OTHER_COMMENT.body)).toBeVisible();
  await expect(section.getByText(secondComment.body)).toBeVisible();
  await expect(section.getByText("Войдите, чтобы комментировать.")).toBeVisible();
  await expect(section.getByRole("link", { name: "Войти" })).toHaveAttribute("href", "/login");
  await expect(section.getByRole("button", { name: "Отправить комментарий" })).toHaveCount(0);
  await expect(section.getByLabel("Комментарий", { exact: true })).toHaveCount(0);
  await expect(section.getByRole("heading", { name: "Мои комментарии к месту" })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});

test("moderator approves and rejects place comments from the queue", async ({ page }) => {
  const comment1 = {
    id: "place-comments-mock-mod-1",
    placeId: PLACE_ID,
    placeName: PLACE.name,
    body: "Комментарий к месту на модерации: первый текст для одобрения.",
  };
  const comment2 = {
    id: "place-comments-mock-mod-2",
    placeId: PLACE_ID,
    placeName: PLACE.name,
    body: "Комментарий к месту на модерации: второй текст для отклонения.",
  };
  let pending = [
    {
      type: "PLACE_COMMENT" as const,
      id: comment1.id,
      createdAt: "2026-12-25T11:00:00Z",
      place: null,
      review: null,
      lostPet: null,
      communityPost: null,
      communityComment: null,
      placeComment: {
        commentId: comment1.id,
        placeId: comment1.placeId,
        placeName: comment1.placeName,
        body: comment1.body,
      },
      slaDueAt: "2026-12-26T11:00:00Z",
      overdue: false,
    },
    {
      type: "PLACE_COMMENT" as const,
      id: comment2.id,
      createdAt: "2026-12-25T11:05:00Z",
      place: null,
      review: null,
      lostPet: null,
      communityPost: null,
      communityComment: null,
      placeComment: {
        commentId: comment2.id,
        placeId: comment2.placeId,
        placeName: comment2.placeName,
        body: comment2.body,
      },
      slaDueAt: "2026-12-26T11:05:00Z",
      overdue: false,
    },
  ];
  const queueRequests: URL[] = [];
  const decisions: string[] = [];
  let rejectBody: unknown = null;

  await mockLoginAndMe(page, MODERATOR_PROFILE);
  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    queueRequests.push(url);
    const type = url.searchParams.get("type");
    if (type !== null && type !== "PLACE_COMMENT") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    await json(route, 200, {
      items: pending,
      total: pending.length,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(
    /\/api\/v1\/moderation\/place-comments\/[^/]+\/approve$/,
    async (route) => {
      if (await preflight(route)) return;
      const id = new URL(route.request().url()).pathname.split("/").at(-2) ?? "";
      decisions.push(`${route.request().method()} ${new URL(route.request().url()).pathname}`);
      pending = pending.filter((item) => item.id !== id);
      await json(route, 200, {
        type: "PLACE_COMMENT",
        id,
        status: "PUBLISHED",
        decidedAt: "2026-12-25T12:10:00Z",
      });
    },
  );
  await page.route(
    /\/api\/v1\/moderation\/place-comments\/[^/]+\/reject$/,
    async (route) => {
      if (await preflight(route)) return;
      const id = new URL(route.request().url()).pathname.split("/").at(-2) ?? "";
      rejectBody = route.request().postDataJSON();
      decisions.push(`${route.request().method()} ${new URL(route.request().url()).pathname}`);
      pending = pending.filter((item) => item.id !== id);
      await json(route, 200, {
        type: "PLACE_COMMENT",
        id,
        status: "REJECTED",
        decidedAt: "2026-12-25T12:12:00Z",
      });
    },
  );

  await signIn(page, MODERATOR_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);

  const card1 = page.locator("article.moderation-card").filter({ hasText: comment1.body });
  await expect(card1).toBeVisible();
  await expect(card1).toContainText("Комментарий к месту");
  await expect(card1).toContainText(comment1.placeName);
  await expect(card1).toContainText("Комментарий к карточке места; автор не раскрывается.");
  await expect(card1).toContainText(comment1.body);
  await expect(card1).toContainText(
    "Одобрение опубликует комментарий на карточке места.",
  );
  await expectNoHorizontalOverflow(page);

  await card1.getByRole("button", { name: "Опубликовать комментарий" }).click();
  await expect(
    page.getByText("Комментарий к месту опубликован и виден на карточке места."),
  ).toBeVisible();
  await expect(card1).toHaveCount(0);

  const card2 = page.locator("article.moderation-card").filter({ hasText: comment2.body });
  await expect(card2).toBeVisible();
  await card2.getByRole("button", { name: "Отклонить" }).click();
  await card2.getByLabel("Причина отклонения").selectOption("SPAM");
  await card2.getByLabel("Комментарий для автора (необязательно)").fill("Реклама в комментарии.");
  await card2.getByRole("button", { name: "Подтвердить отклонение" }).click();
  await expect(
    page.getByText("Комментарий к месту отклонён и не показывается другим пользователям."),
  ).toBeVisible();
  await expect(card2).toHaveCount(0);
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  expect(decisions).toEqual([
    `POST /api/v1/moderation/place-comments/${comment1.id}/approve`,
    `POST /api/v1/moderation/place-comments/${comment2.id}/reject`,
  ]);
  expect(rejectBody).toEqual({ reason: "SPAM", comment: "Реклама в комментарии." });

  await page.getByLabel("Тип заявки").selectOption("PLACE_COMMENT");
  await expect
    .poll(() =>
      queueRequests.some((url) => url.searchParams.get("type") === "PLACE_COMMENT"),
    )
    .toBe(true);
  const last = queueRequests[queueRequests.length - 1];
  expect(last.searchParams.get("type")).toBe("PLACE_COMMENT");
  expect(last.searchParams.get("limit")).toBe("10");
  await expect(page.getByText("Очередь пуста")).toBeVisible();
});
