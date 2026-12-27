import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-12 follower/following list screens.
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

const VIEWER_PROFILE = {
  id: "follow-lists-viewer",
  email: "follow-lists-viewer@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
  phone: null,
  phoneVerified: false,
  trustedPublisher: false,
  trustedSource: null,
  username: "viewer.list",
  displayName: "Вьюер Наблюдатель",
  bio: null,
  avatar: null,
};

const ALICE_SUMMARY = {
  username: "alice.dog",
  displayName: "Алиса Автор",
  avatarUrl: null,
  avatarUrlExpiresAt: null,
  trustedPublisher: true,
};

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

function mockProfile(page: Page, username: string, followersCount: number, followingCount: number) {
  return page.route(new RegExp(`/api/v1/profiles/${username.replace(".", "\\.")}$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      username,
      displayName: "Алиса Автор",
      bio: "Гуляю с собаками и пишу о прогулках.",
      trustedPublisher: true,
      avatar: null,
      postsCount: 0,
      followersCount,
      followingCount,
      following: false,
      self: false,
    });
  });
}

async function mockProfilePosts(page: Page, username: string): Promise<void> {
  await page.route(
    new RegExp(`/api/v1/profiles/${username.replace(".", "\\.")}/posts(\\?.*)?$`),
    async (route) => {
      if (await preflight(route)) return;
      await json(route, 200, { items: [], total: 0, limit: 12, offset: 0 });
    },
  );
}

function followerEntries(): Array<Record<string, unknown>> {
  return Array.from({ length: 22 }, (_, index) => {
    const number = String(index + 1).padStart(2, "0");
    return {
      author: {
        username: `follower${number}`,
        displayName: index === 0 ? "Подписчица Один" : `Подписчик ${index + 1}`,
        avatarUrl: null,
        avatarUrlExpiresAt: null,
        trustedPublisher: index === 0,
      },
      following: false,
      self: false,
    };
  });
}

async function mockLoginAndMe(page: Page, profile: unknown): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "follow-lists-e2e-token",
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
  await page.getByLabel("Email").fill(VIEWER_PROFILE.email);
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

test("guest browses followers with retry and pagination, then opens an empty following list", async ({
  page,
}) => {
  const entries = followerEntries();
  let failFollowers = true;
  let delayNextFollowers = false;
  const requests: URL[] = [];

  await mockProfile(page, "alice.dog", 22, 0);
  await mockProfilePosts(page, "alice.dog");
  await page.route(/\/api\/v1\/profiles\/alice\.dog\/followers(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    requests.push(url);
    if (failFollowers) {
      await json(route, 429, { code: "rate_limited", message: "Too many requests" });
      return;
    }
    if (delayNextFollowers) {
      delayNextFollowers = false;
      await sleep(250);
    }
    const limit = Number(url.searchParams.get("limit") ?? 20);
    const offset = Number(url.searchParams.get("offset") ?? 0);
    const items = entries.slice(offset, offset + limit);
    await json(route, 200, { items, total: entries.length, limit, offset });
  });
  await page.route(/\/api\/v1\/profiles\/alice\.dog\/following(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    const limit = Number(url.searchParams.get("limit") ?? 20);
    const offset = Number(url.searchParams.get("offset") ?? 0);
    await json(route, 200, { items: [], total: 0, limit, offset });
  });

  await page.goto("/u/alice.dog");
  await expect(page.getByRole("heading", { level: 1 })).toContainText("Алиса Автор");
  const followersLink = page.getByRole("link", { name: "Подписчики: 22" });
  await expect(followersLink).toHaveAttribute("href", "/u/alice.dog/followers");
  await followersLink.click();
  await expect(page).toHaveURL(/\/u\/alice\.dog\/followers$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подписчики");

  // First request fails with a localized error; retry shows loading then the list.
  await expect(
    page.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await expect(page.getByRole("heading", { name: "Не удалось загрузить подписчиков" })).toBeVisible();
  failFollowers = false;
  delayNextFollowers = true;
  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(page.getByText("Загружаем подписчиков")).toBeVisible();
  await expect(page.getByText("Подписчиков: 22. Показано: 20.")).toBeVisible();
  expect(requests[requests.length - 1].searchParams.get("limit")).toBe("20");
  expect(requests[requests.length - 1].searchParams.get("offset")).toBe("0");

  const firstRow = page.locator("li.author-relation-row").filter({ hasText: "Подписчица Один" });
  const firstAuthorLink = firstRow.getByRole("link", { name: "Профиль автора Подписчица Один" });
  await expect(firstAuthorLink).toHaveAttribute("href", "/u/follower01");
  await expect(firstAuthorLink).toContainText("@follower01");
  await expect(firstAuthorLink.getByText("Доверенный автор")).toBeVisible();
  await expect(page.locator("li.author-relation-row").getByRole("button")).toHaveCount(0);
  await expect(page.locator(".author-relations__guest").getByRole("link", { name: "Войти" })).toHaveAttribute(
    "href",
    "/login?next=%2Fu%2Falice.dog%2Ffollowers",
  );
  await expectNoHorizontalOverflow(page);

  // Load the remaining two entries.
  await page.getByRole("button", { name: "Показать ещё" }).click();
  await expect(page.getByText("Подписчиков: 22. Показано: 22.")).toBeVisible();
  await expect(page.getByRole("button", { name: "Показать ещё" })).toHaveCount(0);
  expect(requests[requests.length - 1].searchParams.get("offset")).toBe("20");
  await expect(page.getByRole("link", { name: "Профиль автора Подписчик 22" })).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Back to the profile and into the empty following list.
  await page.getByRole("link", { name: "К профилю" }).click();
  await expect(page).toHaveURL(/\/u\/alice\.dog$/);
  await page.getByRole("link", { name: "Подписки: 0" }).click();
  await expect(page).toHaveURL(/\/u\/alice\.dog\/following$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подписки");
  await expect(page.getByText("Подписок пока нет")).toBeVisible();
  await expect(page.getByRole("link", { name: "Открыть профиль" })).toHaveAttribute(
    "href",
    "/u/alice.dog",
  );
  await expectNoHorizontalOverflow(page);
});

test("signed-in viewer sees follow flags and can unfollow and follow with error retry", async ({
  page,
}) => {
  const aliceFollower = {
    author: {
      username: "alice.list",
      displayName: "Алиса Подписчица",
      avatarUrl: null,
      avatarUrlExpiresAt: null,
      trustedPublisher: false,
    },
    following: true,
    self: false,
  };
  const bobFollower = {
    author: {
      username: "bob.list",
      displayName: "Боб Подписчик",
      avatarUrl: null,
      avatarUrlExpiresAt: null,
      trustedPublisher: false,
    },
    following: false,
    self: false,
  };
  const selfEntry = {
    author: {
      username: "viewer.list",
      displayName: "Вьюер Наблюдатель",
      avatarUrl: null,
      avatarUrlExpiresAt: null,
      trustedPublisher: false,
    },
    following: false,
    self: true,
  };
  let failNextFollow = true;
  const followCalls: string[] = [];

  await mockLoginAndMe(page, VIEWER_PROFILE);
  // Community feed gives a UI path to the public profile without reloading the SPA.
  const post = {
    id: "follow-lists-post-1",
    body: "Пост автора для перехода в публичный профиль из ленты.",
    photos: [],
    author: ALICE_SUMMARY,
    feedSource: "FOLLOWING",
    cityId: CITY.id,
    cityName: CITY.name,
    status: "PUBLISHED",
    createdAt: "2026-12-25T10:00:00Z",
    updatedAt: "2026-12-25T10:00:00Z",
    publishedAt: "2026-12-25T10:00:00Z",
    moderatedAt: null,
    rejectionReason: null,
    rejectionComment: null,
  };
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: [post], total: 1, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/community\/comments\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await mockProfile(page, "alice.dog", 3, 1);
  await mockProfilePosts(page, "alice.dog");
  await page.route(/\/api\/v1\/profiles\/alice\.dog\/followers(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    const limit = Number(url.searchParams.get("limit") ?? 20);
    const offset = Number(url.searchParams.get("offset") ?? 0);
    const items = [aliceFollower, bobFollower, selfEntry];
    await json(route, 200, { items, total: items.length, limit, offset });
  });
  await page.route(/\/api\/v1\/profiles\/(alice|bob)\.list\/follow$/, async (route) => {
    if (await preflight(route)) return;
    const username = new URL(route.request().url()).pathname.split("/").at(-2) ?? "";
    const method = route.request().method();
    followCalls.push(`${method} ${username}`);
    if (method === "POST" && failNextFollow) {
      failNextFollow = false;
      await json(route, 429, { code: "rate_limited", message: "Too many requests" });
      return;
    }
    await json(route, 200, {
      following: method === "POST",
      followersCount: 1,
      followingCount: 1,
    });
  });

  await signIn(page);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  await page.getByRole("link", { name: "Профиль автора Алиса Автор" }).click();
  await expect(page).toHaveURL(/\/u\/alice\.dog$/);
  await expect(page.getByRole("link", { name: "Подписчики: 3" })).toBeVisible();
  await page.getByRole("link", { name: "Подписчики: 3" }).click();
  await expect(page).toHaveURL(/\/u\/alice\.dog\/followers$/);
  await expect(page.getByText("Подписчиков: 3. Показано: 3.")).toBeVisible();
  await expect(page.locator(".author-relations__guest")).toHaveCount(0);

  const aliceRow = page.locator("li.author-relation-row").filter({ hasText: "Алиса Подписчица" });
  const bobRow = page.locator("li.author-relation-row").filter({ hasText: "Боб Подписчик" });
  const selfRow = page.locator("li.author-relation-row").filter({ hasText: "Вьюер Наблюдатель" });
  await expect(aliceRow.getByRole("button", { name: "Отписаться" })).toBeVisible();
  await expect(bobRow.getByRole("button", { name: "Подписаться" })).toBeVisible();
  await expect(selfRow.getByText("Это вы")).toBeVisible();
  await expect(selfRow.getByRole("button")).toHaveCount(0);
  await expectNoHorizontalOverflow(page);

  // Unfollow alice.list.
  await aliceRow.getByRole("button", { name: "Отписаться" }).click();
  await expect(page.getByText("Вы отписались от @alice.list.")).toBeVisible();
  await expect(aliceRow.getByRole("button", { name: "Подписаться" })).toBeVisible();
  expect(followCalls).toEqual(["DELETE alice.list"]);

  // Follow bob.list: first attempt is rate-limited inline, retry succeeds.
  await bobRow.getByRole("button", { name: "Подписаться" }).click();
  await expect(
    bobRow.getByText("Слишком много запросов. Попробуйте чуть позже."),
  ).toBeVisible();
  await expect(bobRow.getByRole("button", { name: "Подписаться" })).toBeEnabled();
  await bobRow.getByRole("button", { name: "Подписаться" }).click();
  await expect(page.getByText("Вы подписались на @bob.list.")).toBeVisible();
  await expect(bobRow.getByRole("button", { name: "Отписаться" })).toBeVisible();
  await expect(bobRow.getByText("Слишком много запросов")).toHaveCount(0);
  expect(followCalls).toEqual([
    "DELETE alice.list",
    "POST bob.list",
    "POST bob.list",
  ]);
  await expectNoHorizontalOverflow(page);
});
