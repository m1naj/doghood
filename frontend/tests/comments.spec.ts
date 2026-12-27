import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-4 community comments and moderation.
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

const BASE_PROFILE = {
  id: "comments-e2e-user",
  email: "comments-e2e@example.com",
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
  id: "comments-e2e-trusted",
  email: "comments-trusted@example.com",
  trustedPublisher: true,
  trustedSource: "MANUAL",
};

const MODERATOR_PROFILE = {
  ...BASE_PROFILE,
  id: "comments-e2e-moderator",
  email: "comments-moderator@example.com",
  role: "MODERATOR",
};

const POST = {
  id: "comments-mock-post-1",
  body: "Публикация для комментариев: утренняя прогулка с собакой в парке.",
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

const OTHER_COMMENT = {
  id: "comments-mock-other-1",
  postId: POST.id,
  body: "Комментарий другого жителя: присоединяюсь к прогулке по утрам.",
  status: "PUBLISHED",
  createdAt: "2026-12-24T10:00:00Z",
  updatedAt: "2026-12-24T10:00:00Z",
  publishedAt: "2026-12-24T10:00:00Z",
  moderatedAt: "2026-12-24T10:05:00Z",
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
      token: "comments-e2e-token",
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

async function mockCommunityBase(page: Page, withDelay = false): Promise<void> {
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    if (withDelay) await sleep(250);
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

test("regular user comments with moderation, sees own status and can delete", async ({
  page,
}) => {
  await mockLoginAndMe(page, BASE_PROFILE);
  await mockCommunityBase(page);

  let myComments: Array<Record<string, unknown>> = [];
  let publicComments: Array<Record<string, unknown>> = [];
  let failNextPost = false;
  const postedBodies: unknown[] = [];
  const deletedIds: string[] = [];

  await page.route(/\/api\/v1\/community\/comments\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, myComments);
  });
  await page.route(
    /\/api\/v1\/community\/posts\/[^/]+\/comments(\?.*)?$/,
    async (route) => {
      if (await preflight(route)) return;
      if (route.request().method() === "GET") {
        await sleep(200);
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
          await json(route, 429, {
            code: "rate_limited",
            message: "Too many requests",
          });
          return;
        }
        const created = {
          id: `comments-mock-pending-${myComments.length + 1}`,
          postId: POST.id,
          body: body.body,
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
    },
  );
  await page.route(/\/api\/v1\/community\/comments\/[^/]+$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "DELETE") {
      await route.fallback();
      return;
    }
    const id = new URL(route.request().url()).pathname.split("/").at(-1) ?? "";
    deletedIds.push(id);
    myComments = myComments.filter((item) => item.id !== id);
    publicComments = publicComments.filter((item) => item.id !== id);
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await signIn(page);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  const feedSection = page.getByRole("region", { name: "Лента города Москва" });
  const postCard = feedSection.locator("article.post-card");
  await expect(postCard).toHaveCount(1);

  const toggle = postCard.getByRole("button", { name: "Комментарии", exact: true });
  await toggle.click();
  const commentsPanel = postCard.getByRole("region", { name: "Комментарии к публикации" });
  await expect(commentsPanel.getByText("Загружаем комментарии…")).toBeVisible();
  await expect(
    commentsPanel.getByText("Комментариев пока нет. Напишите первый комментарий."),
  ).toBeVisible();

  const submit = commentsPanel.getByRole("button", { name: "Отправить комментарий" });
  await expect(submit).toBeDisabled();
  await commentsPanel.getByLabel("Комментарий", { exact: true }).fill("Мой первый комментарий к публикации.");
  await expect(submit).toBeEnabled();
  await expect(
    commentsPanel.getByText("Комментарий появится после проверки модератором."),
  ).toBeVisible();
  await submit.click();

  await expect(
    commentsPanel.getByText("Комментарий отправлен на модерацию. Он появится после проверки."),
  ).toBeVisible();
  await expect(commentsPanel.getByLabel("Комментарий", { exact: true })).toHaveValue("");
  await expect(
    commentsPanel.getByText("Комментариев пока нет. Напишите первый комментарий."),
  ).toBeVisible();
  expect(postedBodies).toEqual([{ body: "Мой первый комментарий к публикации." }]);

  const mineSection = page.getByRole("region", { name: "Мои комментарии" });
  const mineCard = mineSection.locator("article.post-card--mine");
  await expect(mineCard).toHaveCount(1);
  await expect(mineCard).toContainText("На модерации");
  await expect(mineCard).toContainText("Мой первый комментарий к публикации.");
  await expect(mineCard).toContainText(
    "Видно только вам, пока модератор не проверит комментарий.",
  );
  await expectNoHorizontalOverflow(page);

  // Server error on submit keeps the text and shows the localized error.
  await commentsPanel
    .getByLabel("Комментарий", { exact: true })
    .fill("Комментарий, который сначала упрётся в лимит.");
  failNextPost = true;
  await submit.click();
  await expect(
    commentsPanel.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await expect(commentsPanel.getByLabel("Комментарий", { exact: true })).toHaveValue(
    "Комментарий, который сначала упрётся в лимит.",
  );
  await expect(submit).toBeEnabled();

  await submit.click();
  await expect(
    commentsPanel.getByText("Комментарий отправлен на модерацию. Он появится после проверки."),
  ).toBeVisible();
  await expect(mineCard).toHaveCount(2);

  // Delete the newest own comment.
  const newestCard = mineSection
    .locator("article.post-card--mine")
    .filter({ hasText: "Комментарий, который сначала упрётся в лимит." });
  await newestCard.getByRole("button", { name: "Удалить комментарий" }).click();
  await expect(page.getByText("Комментарий удалён.")).toBeVisible();
  await expect(newestCard).toHaveCount(0);
  expect(deletedIds).toHaveLength(1);

  await mineSection
    .locator("article.post-card--mine")
    .getByRole("button", { name: "Удалить комментарий" })
    .click();
  await expect(
    mineSection.getByText("Вы ещё не комментировали"),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("trusted author publishes a comment immediately and can block another commenter", async ({
  page,
}) => {
  await mockLoginAndMe(page, TRUSTED_PROFILE);
  await mockCommunityBase(page);

  let publicComments: Array<Record<string, unknown>> = [{ ...OTHER_COMMENT }];
  let myComments: Array<Record<string, unknown>> = [];
  const blockRequests: unknown[] = [];

  await page.route(/\/api\/v1\/community\/comments\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, myComments);
  });
  await page.route(
    /\/api\/v1\/community\/posts\/[^/]+\/comments(\?.*)?$/,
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
          id: "comments-mock-trusted-1",
          postId: POST.id,
          body: body.body,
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
      id: "comments-mock-block-1",
      targetType: body.targetType,
      createdAt: "2026-12-24T12:05:00Z",
    });
  });

  await signIn(page, TRUSTED_PROFILE.email);
  await openMainTab(page, "Сообщество");
  const feedSection = page.getByRole("region", { name: "Лента города Москва" });
  const postCard = feedSection.locator("article.post-card");
  await postCard.getByRole("button", { name: "Комментарии", exact: true }).click();
  const commentsPanel = postCard.getByRole("region", { name: "Комментарии к публикации" });
  await expect(commentsPanel.getByText("Комментарий другого жителя: присоединяюсь")).toBeVisible();
  await expect(
    commentsPanel.getByText("Комментариев: 1. Показано: 1."),
  ).toBeVisible();

  const otherItem = commentsPanel
    .locator("li.comment-item")
    .filter({ hasText: OTHER_COMMENT.body });
  await expect(otherItem.getByRole("button", { name: "Пожаловаться" })).toBeVisible();

  await expect(
    commentsPanel.getByText("Вы доверенный автор: комментарий появится сразу."),
  ).toBeVisible();
  await commentsPanel
    .getByLabel("Комментарий", { exact: true })
    .fill("Доверенный автор: комментарий виден сразу.");
  await commentsPanel.getByRole("button", { name: "Отправить комментарий" }).click();
  await expect(
    commentsPanel.getByText("Комментарий опубликован сразу — вы доверенный автор."),
  ).toBeVisible();
  await expect(
    commentsPanel.getByText("Комментариев: 2. Показано: 2."),
  ).toBeVisible();
  const ownItem = commentsPanel
    .locator("li.comment-item")
    .filter({ hasText: "Доверенный автор: комментарий виден сразу." });
  await expect(ownItem).toContainText("Это ваш комментарий.");
  await expect(ownItem.getByRole("button", { name: "Заблокировать автора" })).toHaveCount(0);
  await expect(ownItem.getByRole("button", { name: "Пожаловаться" })).toHaveCount(0);

  // Block the other commenter from the comment itself.
  await otherItem.getByRole("button", { name: "Заблокировать автора" }).click();
  await expect(
    otherItem.getByText(/Скрыть комментарии этого автора\?/),
  ).toBeVisible();
  await otherItem.getByRole("button", { name: "Заблокировать", exact: true }).click();
  await expect(
    page.getByText("Автор комментария заблокирован. Его комментарии скрыты из вашей ленты."),
  ).toBeVisible();
  expect(blockRequests).toEqual([
    { targetType: "COMMUNITY_COMMENT", targetId: OTHER_COMMENT.id },
  ]);

  // Feed reloads after blocking; reopening comments shows only the trusted comment.
  const reloadedPostCard = page
    .getByRole("region", { name: "Лента города Москва" })
    .locator("article.post-card");
  await expect(reloadedPostCard).toHaveCount(1);
  await reloadedPostCard.getByRole("button", { name: "Комментарии", exact: true }).click();
  const reloadedPanel = reloadedPostCard.getByRole("region", {
    name: "Комментарии к публикации",
  });
  await expect(
    reloadedPanel.getByText("Комментариев: 1. Показано: 1."),
  ).toBeVisible();
  await expect(reloadedPanel.getByText(OTHER_COMMENT.body)).toHaveCount(0);
  await expect(
    reloadedPanel.getByText("Доверенный автор: комментарий виден сразу."),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("moderator approves and rejects comments from the queue", async ({ page }) => {
  const comment1 = {
    id: "comments-mock-mod-1",
    postId: POST.id,
    postPreview: "Публикация для комментариев: утренняя прогулка с собакой в парке.",
    body: "Комментарий на модерации: первый текст для одобрения.",
  };
  const comment2 = {
    id: "comments-mock-mod-2",
    postId: POST.id,
    postPreview: "Публикация для комментариев: утренняя прогулка с собакой в парке.",
    body: "Комментарий на модерации: второй текст для отклонения.",
  };
  let pending = [
    {
      type: "COMMUNITY_COMMENT" as const,
      id: comment1.id,
      createdAt: "2026-12-24T11:00:00Z",
      place: null,
      review: null,
      lostPet: null,
      communityPost: null,
      communityComment: {
        commentId: comment1.id,
        postId: comment1.postId,
        postPreview: comment1.postPreview,
        body: comment1.body,
      },
      slaDueAt: "2026-12-25T11:00:00Z",
      overdue: false,
    },
    {
      type: "COMMUNITY_COMMENT" as const,
      id: comment2.id,
      createdAt: "2026-12-24T11:05:00Z",
      place: null,
      review: null,
      lostPet: null,
      communityPost: null,
      communityComment: {
        commentId: comment2.id,
        postId: comment2.postId,
        postPreview: comment2.postPreview,
        body: comment2.body,
      },
      slaDueAt: "2026-12-25T11:05:00Z",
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
    if (type !== null && type !== "COMMUNITY_COMMENT") {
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
    /\/api\/v1\/moderation\/community-comments\/[^/]+\/approve$/,
    async (route) => {
      if (await preflight(route)) return;
      const id = new URL(route.request().url()).pathname.split("/").at(-2) ?? "";
      decisions.push(`${route.request().method()} ${new URL(route.request().url()).pathname}`);
      pending = pending.filter((item) => item.id !== id);
      await json(route, 200, {
        type: "COMMUNITY_COMMENT",
        id,
        status: "PUBLISHED",
        decidedAt: "2026-12-24T12:10:00Z",
      });
    },
  );
  await page.route(
    /\/api\/v1\/moderation\/community-comments\/[^/]+\/reject$/,
    async (route) => {
      if (await preflight(route)) return;
      const id = new URL(route.request().url()).pathname.split("/").at(-2) ?? "";
      rejectBody = route.request().postDataJSON();
      decisions.push(`${route.request().method()} ${new URL(route.request().url()).pathname}`);
      pending = pending.filter((item) => item.id !== id);
      await json(route, 200, {
        type: "COMMUNITY_COMMENT",
        id,
        status: "REJECTED",
        decidedAt: "2026-12-24T12:12:00Z",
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
  await expect(card1).toContainText("Комментарий сообщества");
  await expect(card1).toContainText("Комментарий к публикации");
  await expect(card1).toContainText(`Публикация: ${comment1.postPreview}`);
  await expect(card1).toContainText(comment1.body);
  await expect(card1).toContainText(
    "Одобрение опубликует комментарий под публикацией.",
  );
  await expectNoHorizontalOverflow(page);

  await card1.getByRole("button", { name: "Опубликовать комментарий" }).click();
  await expect(
    page.getByText("Комментарий опубликован и виден под публикацией."),
  ).toBeVisible();
  await expect(card1).toHaveCount(0);

  const card2 = page.locator("article.moderation-card").filter({ hasText: comment2.body });
  await expect(card2).toBeVisible();
  await card2.getByRole("button", { name: "Отклонить" }).click();
  await card2.getByLabel("Причина отклонения").selectOption("SPAM");
  await card2.getByLabel("Комментарий для автора (необязательно)").fill("Реклама в комментарии.");
  await card2.getByRole("button", { name: "Подтвердить отклонение" }).click();
  await expect(
    page.getByText("Комментарий отклонён и не показывается другим пользователям."),
  ).toBeVisible();
  await expect(card2).toHaveCount(0);
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  expect(decisions).toEqual([
    `POST /api/v1/moderation/community-comments/${comment1.id}/approve`,
    `POST /api/v1/moderation/community-comments/${comment2.id}/reject`,
  ]);
  expect(rejectBody).toEqual({ reason: "SPAM", comment: "Реклама в комментарии." });

  await page.getByLabel("Тип заявки").selectOption("COMMUNITY_COMMENT");
  await expect
    .poll(() =>
      queueRequests.some((url) => url.searchParams.get("type") === "COMMUNITY_COMMENT"),
    )
    .toBe(true);
  const last = queueRequests[queueRequests.length - 1];
  expect(last.searchParams.get("type")).toBe("COMMUNITY_COMMENT");
  expect(last.searchParams.get("limit")).toBe("10");
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  await expect(card1).toHaveCount(0);
  await expect(card2).toHaveCount(0);
});
