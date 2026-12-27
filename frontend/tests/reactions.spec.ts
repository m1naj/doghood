import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-5 reactions on community posts/comments.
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
  id: "reactions-e2e-user",
  email: "reactions-e2e@example.com",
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

const POST_ID = "reactions-mock-post-1";
const COMMENT_ID = "reactions-mock-comment-1";

const POST = {
  id: POST_ID,
  body: "Публикация для проверки реакций: вечерняя прогулка с собакой.",
  cityId: CITY.id,
  cityName: CITY.name,
  status: "PUBLISHED",
  createdAt: "2026-12-25T09:00:00Z",
  updatedAt: "2026-12-25T09:05:00Z",
  publishedAt: "2026-12-25T09:05:00Z",
  moderatedAt: "2026-12-25T09:05:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const COMMENT = {
  id: COMMENT_ID,
  postId: POST_ID,
  body: "Комментарий жителя города: присоединяюсь к прогулке.",
  status: "PUBLISHED",
  createdAt: "2026-12-25T10:00:00Z",
  updatedAt: "2026-12-25T10:00:00Z",
  publishedAt: "2026-12-25T10:00:00Z",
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
      token: "reactions-e2e-token",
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

function summary(
  targetType: "COMMUNITY_POST" | "COMMUNITY_COMMENT",
  targetId: string,
  myReaction: "SUPPORT" | "PAW" | null,
  others: { support: number; paw: number },
) {
  const support = others.support + (myReaction === "SUPPORT" ? 1 : 0);
  const paw = others.paw + (myReaction === "PAW" ? 1 : 0);
  return {
    targetType,
    targetId,
    counts: { SUPPORT: support, PAW: paw },
    total: support + paw,
    myReaction,
  };
}

test("authenticated user sets, switches, removes reactions on a post and a comment and sees errors", async ({
  page,
}) => {
  let postReaction: "SUPPORT" | "PAW" | null = null;
  let commentReaction: "SUPPORT" | "PAW" | null = null;
  let failNextPostPut = false;
  const postCalls: string[] = [];
  const commentCalls: string[] = [];

  await mockLoginAndMe(page, PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      items: [
        {
          ...POST,
          reactions: summary("COMMUNITY_POST", POST_ID, postReaction, { support: 1, paw: 0 }),
        },
      ],
      total: 1,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/community\/comments\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/community\/posts\/[^/]+\/comments(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      items: [
        {
          ...COMMENT,
          reactions: summary("COMMUNITY_COMMENT", COMMENT_ID, commentReaction, {
            support: 0,
            paw: 1,
          }),
        },
      ],
      total: 1,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(/\/api\/v1\/community\/posts\/[^/]+\/reaction$/, async (route) => {
    if (await preflight(route)) return;
    const method = route.request().method();
    if (method === "PUT") {
      const body = route.request().postDataJSON() as { reaction: "SUPPORT" | "PAW" };
      postCalls.push(`PUT ${body.reaction}`);
      if (failNextPostPut) {
        failNextPostPut = false;
        await json(route, 429, { code: "rate_limited", message: "Too many requests" });
        return;
      }
      postReaction = body.reaction;
    } else if (method === "DELETE") {
      postCalls.push("DELETE");
      postReaction = null;
    } else {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(
      route,
      200,
      summary("COMMUNITY_POST", POST_ID, postReaction, { support: 1, paw: 0 }),
    );
  });
  await page.route(/\/api\/v1\/community\/comments\/[^/]+\/reaction$/, async (route) => {
    if (await preflight(route)) return;
    const method = route.request().method();
    if (method === "PUT") {
      const body = route.request().postDataJSON() as { reaction: "SUPPORT" | "PAW" };
      commentCalls.push(`PUT ${body.reaction}`);
      commentReaction = body.reaction;
    } else if (method === "DELETE") {
      commentCalls.push("DELETE");
      commentReaction = null;
    } else {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(
      route,
      200,
      summary("COMMUNITY_COMMENT", COMMENT_ID, commentReaction, { support: 0, paw: 1 }),
    );
  });

  await signIn(page);
  await openMainTab(page, "Сообщество");
  const postCard = page
    .getByRole("region", { name: "Лента города Москва" })
    .locator("article.post-card");
  await expect(postCard).toHaveCount(1);

  const postReactions = postCard.locator(".reactions").first();
  const support = postReactions.getByRole("button", { name: /Поддержать/ });
  const paw = postReactions.getByRole("button", { name: /Лапа/ });
  await expect(support).toHaveAttribute("aria-pressed", "false");
  await expect(support).toContainText("1");
  await expect(paw).toHaveAttribute("aria-pressed", "false");
  await expect(paw).toContainText("0");

  await support.click();
  await expect(support).toHaveAttribute("aria-pressed", "true");
  await expect(support).toContainText("2");
  expect(postCalls).toEqual(["PUT SUPPORT"]);

  await paw.click();
  await expect(paw).toHaveAttribute("aria-pressed", "true");
  await expect(paw).toContainText("1");
  await expect(support).toHaveAttribute("aria-pressed", "false");
  await expect(support).toContainText("1");
  expect(postCalls).toEqual(["PUT SUPPORT", "PUT PAW"]);

  // Clicking the active reaction removes it.
  await paw.click();
  await expect(paw).toHaveAttribute("aria-pressed", "false");
  await expect(paw).toContainText("0");
  await expect(support).toContainText("1");
  expect(postCalls).toEqual(["PUT SUPPORT", "PUT PAW", "DELETE"]);

  // Rate-limit error keeps the previous state and clears on retry.
  failNextPostPut = true;
  await support.click();
  await expect(
    postReactions.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await expect(support).toHaveAttribute("aria-pressed", "false");
  await expect(support).toContainText("1");
  await support.click();
  await expect(support).toHaveAttribute("aria-pressed", "true");
  await expect(support).toContainText("2");
  await expect(
    postReactions.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toHaveCount(0);
  expect(postCalls).toEqual([
    "PUT SUPPORT",
    "PUT PAW",
    "DELETE",
    "PUT SUPPORT",
    "PUT SUPPORT",
  ]);
  await expectNoHorizontalOverflow(page);

  // Reactions on a published comment.
  await postCard.getByRole("button", { name: "Комментарии", exact: true }).click();
  const commentsPanel = postCard.getByRole("region", { name: "Комментарии к публикации" });
  const commentItem = commentsPanel.locator("li.comment-item");
  await expect(commentItem).toHaveCount(1);
  const commentReactions = commentItem.locator(".reactions");
  const commentSupport = commentReactions.getByRole("button", { name: /Поддержать/ });
  const commentPaw = commentReactions.getByRole("button", { name: /Лапа/ });
  await expect(commentSupport).toContainText("0");
  await expect(commentPaw).toContainText("1");

  await commentSupport.click();
  await expect(commentSupport).toHaveAttribute("aria-pressed", "true");
  await expect(commentSupport).toContainText("1");
  await expect(commentPaw).toContainText("1");

  await commentPaw.click();
  await expect(commentPaw).toHaveAttribute("aria-pressed", "true");
  await expect(commentPaw).toContainText("2");
  await expect(commentSupport).toHaveAttribute("aria-pressed", "false");
  await expect(commentSupport).toContainText("0");

  await commentPaw.click();
  await expect(commentPaw).toHaveAttribute("aria-pressed", "false");
  await expect(commentPaw).toContainText("1");
  expect(commentCalls).toEqual(["PUT SUPPORT", "PUT PAW", "DELETE"]);
  await expectNoHorizontalOverflow(page);
});

test("guest sees read-only reaction counts without reaction buttons", async ({ page }) => {
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [CITY]);
  });
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      items: [
        {
          ...POST,
          reactions: summary("COMMUNITY_POST", POST_ID, null, { support: 3, paw: 1 }),
        },
      ],
      total: 1,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(/\/api\/v1\/community\/posts\/[^/]+\/comments(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      items: [
        {
          ...COMMENT,
          reactions: summary("COMMUNITY_COMMENT", COMMENT_ID, null, { support: 2, paw: 0 }),
        },
      ],
      total: 1,
      limit: 10,
      offset: 0,
    });
  });

  await page.goto("/community");
  await expect(page.getByRole("heading", { name: "Город ленты" })).toBeVisible();
  await page.getByRole("button", { name: "Москва", exact: true }).click();
  await expect(page.getByText("Выбран город: Москва.")).toBeVisible();
  const postCard = page
    .getByRole("region", { name: "Лента города Москва" })
    .locator("article.post-card");
  await expect(postCard.getByText(POST.body)).toBeVisible();
  await expect(postCard.getByLabel("Поддержать: 3")).toBeVisible();
  await expect(postCard.getByLabel("Лапа: 1")).toBeVisible();
  await expect(postCard.getByRole("button", { name: /Поддержать/ })).toHaveCount(0);
  await expect(postCard.getByRole("button", { name: /Лапа/ })).toHaveCount(0);

  await postCard.getByRole("button", { name: "Комментарии", exact: true }).click();
  const commentsPanel = postCard.getByRole("region", { name: "Комментарии к публикации" });
  await expect(commentsPanel.getByText(COMMENT.body)).toBeVisible();
  await expect(commentsPanel.getByLabel("Поддержать: 2")).toBeVisible();
  await expect(commentsPanel.getByLabel("Лапа: 0")).toBeVisible();
  await expect(commentsPanel.getByRole("button", { name: /Поддержать/ })).toHaveCount(0);
  await expect(commentsPanel.getByText("Войдите, чтобы комментировать.")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});
