import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-1 user-level blocking in the community.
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
  id: "blocks-e2e-user",
  email: "blocks-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const OWN_POST = {
  id: "post-own-1",
  body: "Моя публикация: утренняя прогулка с собакой у пруда.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "PUBLISHED",
  createdAt: "2026-12-22T09:00:00Z",
  updatedAt: "2026-12-22T09:00:00Z",
  publishedAt: "2026-12-22T09:00:00Z",
  moderatedAt: "2026-12-22T09:00:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const OTHER_POST = {
  id: "post-other-1",
  body: "Публикация другого автора: ищем компанию для прогулки в выходные.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "PUBLISHED",
  createdAt: "2026-12-22T10:00:00Z",
  updatedAt: "2026-12-22T10:00:00Z",
  publishedAt: "2026-12-22T10:00:00Z",
  moderatedAt: "2026-12-22T10:00:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const THIRD_POST = {
  id: "post-third-1",
  body: "Публикация третьего автора: новая площадка для выгула собак.",
  cityId: CITY.id,
  cityName: "Москва",
  status: "PUBLISHED",
  createdAt: "2026-12-22T11:00:00Z",
  updatedAt: "2026-12-22T11:00:00Z",
  publishedAt: "2026-12-22T11:00:00Z",
  moderatedAt: "2026-12-22T11:00:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const BLOCK = {
  id: "block-1",
  targetType: "COMMUNITY_POST",
  createdAt: "2026-12-24T12:00:00Z",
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
      token: "blocks-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
      profile: PROFILE,
    });
  });
  await page.route("**/api/v1/me", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, PROFILE);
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

test("authorized user blocks a community author with confirmation, error handling and feed reload", async ({
  page,
}) => {
  let blocked = false;
  let blockAttempts = 0;
  const blockBodies: unknown[] = [];
  const feedRequests: URL[] = [];

  await mockLoginAndShell(page);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    feedRequests.push(url);
    const visible = blocked ? [OWN_POST, THIRD_POST] : [OWN_POST, OTHER_POST, THIRD_POST];
    await json(route, 200, {
      items: visible,
      total: visible.length,
      limit: Number(url.searchParams.get("limit") ?? 10),
      offset: Number(url.searchParams.get("offset") ?? 0),
    });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [OWN_POST]);
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route("**/api/v1/blocks", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    blockAttempts += 1;
    blockBodies.push(route.request().postDataJSON());
    if (blockAttempts === 1) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    blocked = true;
    await json(route, 201, BLOCK);
  });

  await signIn(page);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  const feedSection = page.getByRole("region", { name: "Лента города Москва" });
  await expect(feedSection.locator(".community-summary")).toHaveText(
    "Опубликовано постов: 3. Показано: 3.",
  );

  const ownCard = feedSection.locator("article.post-card").filter({ hasText: OWN_POST.body });
  const otherCard = feedSection.locator("article.post-card").filter({ hasText: OTHER_POST.body });
  const thirdCard = feedSection.locator("article.post-card").filter({ hasText: THIRD_POST.body });
  await expect(otherCard).toBeVisible();
  // Secondary actions live in each post's three-dot menu.
  const ownMenuTrigger = ownCard.getByRole("button", { name: "Действия с публикацией" });
  await ownMenuTrigger.click();
  await expect(ownCard.getByRole("menuitem", { name: "Удалить публикацию" })).toBeVisible();
  await expect(ownCard.getByRole("menuitem", { name: "Пожаловаться" })).toHaveCount(0);
  await expect(ownCard.getByRole("menuitem", { name: "Заблокировать автора" })).toHaveCount(0);
  await ownMenuTrigger.click();

  await expect(otherCard.getByRole("button", { name: "Действия с публикацией" })).toBeVisible();
  await expect(thirdCard.getByRole("button", { name: "Действия с публикацией" })).toBeVisible();
  await expect(otherCard.getByRole("button", { name: "Заблокировать автора" })).toHaveCount(0);
  await otherCard.getByRole("button", { name: "Действия с публикацией" }).click();
  await expect(otherCard.getByRole("menuitem", { name: "Пожаловаться" })).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Opening the confirmation and cancelling sends no request.
  await otherCard.getByRole("menuitem", { name: "Заблокировать автора" }).click();
  const confirm = otherCard.getByRole("group", {
    name: "Подтверждение блокировки автора",
  });
  await expect(confirm).toBeVisible();
  await expect(confirm).toContainText("Скрыть публикации этого автора из вашей ленты?");
  await confirm.getByRole("button", { name: "Отмена" }).click();
  await expect(confirm).toHaveCount(0);
  expect(blockAttempts).toBe(0);

  // Server error is shown inline; retry succeeds and reloads the feed without the author's posts.
  await otherCard.getByRole("button", { name: "Действия с публикацией" }).click();
  await otherCard.getByRole("menuitem", { name: "Заблокировать автора" }).click();
  await confirm.getByRole("button", { name: "Заблокировать", exact: true }).click();
  await expect(
    confirm.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  expect(blockAttempts).toBe(1);
  expect(blockBodies[0]).toEqual({
    targetType: "COMMUNITY_POST",
    targetId: OTHER_POST.id,
  });

  await confirm.getByRole("button", { name: "Заблокировать", exact: true }).click();
  await expect(
    page.getByText("Автор публикации заблокирован. Его публикации скрыты из вашей ленты."),
  ).toBeVisible();
  await expect(feedSection.locator(".community-summary")).toHaveText(
    "Опубликовано постов: 2. Показано: 2.",
  );
  await expect(feedSection.getByText(OTHER_POST.body)).toHaveCount(0);
  await expect(feedSection.getByText(OWN_POST.body)).toBeVisible();
  await expect(feedSection.getByText(THIRD_POST.body)).toBeVisible();
  await expect(feedSection.getByRole("button", { name: "Заблокировать автора" })).toHaveCount(0);
  await thirdCard.getByRole("button", { name: "Действия с публикацией" }).click();
  await expect(thirdCard.getByRole("menuitem", { name: "Заблокировать автора" })).toBeVisible();
  await thirdCard.getByRole("button", { name: "Действия с публикацией" }).click();
  expect(blockAttempts).toBe(2);
  expect(feedRequests.length).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);
});

test("blocks page handles guest access, load error, unblock error and successful unblock", async ({
  page,
}) => {
  // Guest sees a login CTA and no list requests are made.
  await page.goto("/blocks");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Заблокированные авторы");
  await expect(page.getByRole("heading", { name: "Войдите в аккаунт" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти" })).toHaveAttribute("href", "/login");
  await expectNoHorizontalOverflow(page);

  let failList = true;
  let listAttempts = 0;
  let deleteAttempts = 0;
  const deletePaths: string[] = [];

  await mockLoginAndShell(page);
  await page.route("**/api/v1/blocks", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    listAttempts += 1;
    if (failList) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 200, [BLOCK]);
  });
  await page.route("**/api/v1/blocks/block-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "DELETE") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    deleteAttempts += 1;
    deletePaths.push(new URL(route.request().url()).pathname);
    if (deleteAttempts === 1) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });

  await signIn(page);
  await expect(page.getByRole("link", { name: "Открыть блокировки" })).toHaveAttribute(
    "href",
    "/blocks",
  );
  await page.getByRole("link", { name: "Открыть блокировки" }).click();
  await expect(page).toHaveURL(/\/blocks$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Заблокированные авторы");
  await expect(page.getByRole("heading", { name: "Не удалось загрузить блокировки" })).toBeVisible();
  expect(listAttempts).toBeGreaterThanOrEqual(1);

  failList = false;
  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(page.getByText("Автор публикации в сообществе")).toBeVisible();
  await expect(page.getByText(/Заблокирован:/)).toBeVisible();
  const row = page.locator("article.block-row");
  await expect(row).toContainText("Автор публикации в сообществе");
  await expect(row).toContainText("Публикации этого автора скрыты из вашей ленты");
  await expectNoHorizontalOverflow(page);

  const unblockButton = row.getByRole("button", { name: "Разблокировать" });
  await unblockButton.click();
  await expect(
    row.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  expect(deleteAttempts).toBe(1);
  await unblockButton.click();
  await expect(
    page.getByText("Пользователь разблокирован. Его публикации снова видны в ленте сообщества."),
  ).toBeVisible();
  await expect(page.getByRole("heading", { name: "Вы никого не блокировали" })).toBeVisible();
  await expect(page.locator("article.block-row")).toHaveCount(0);
  await expect(page.getByRole("link", { name: "Открыть сообщество" }).first()).toHaveAttribute(
    "href",
    "/community",
  );
  expect(deleteAttempts).toBe(2);
  expect(deletePaths).toEqual(["/api/v1/blocks/block-1", "/api/v1/blocks/block-1"]);
  await expectNoHorizontalOverflow(page);
});
