import { expect, test, type Page, type Route } from "@playwright/test";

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

const PHOTO_DATA_URL =
  "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

const AVATAR = {
  mimeType: "image/png",
  sizeBytes: 68,
  createdAt: "2026-12-25T12:00:00Z",
  downloadUrl: PHOTO_DATA_URL,
  downloadUrlExpiresAt: "2026-12-25T12:05:00Z",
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

async function mockSession(page: Page, profile: Record<string, unknown>): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "author-profile-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-26T00:00:00Z",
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
  const link = page.getByRole("link", { name: name === "Сообщество" ? /^(Сообщество|Лента)$/ : name, exact: name !== "Сообщество" });
  await link.focus();
  await page.keyboard.press("Enter");
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
  expect(overflow).toBe(false);
}

const REACTIONS_EMPTY = {
  targetType: "COMMUNITY_POST",
  counts: { SUPPORT: 0, PAW: 0 },
  total: 0,
  myReaction: null,
};

function feedPost(overrides: Record<string, unknown>) {
  return {
    id: "post-default",
    body: "Текст публикации для ленты.",
    photos: [],
    cityId: CITY.id,
    cityName: "Москва",
    status: "PUBLISHED",
    createdAt: "2026-12-25T10:00:00Z",
    updatedAt: "2026-12-25T10:00:00Z",
    publishedAt: "2026-12-25T10:00:00Z",
    moderatedAt: "2026-12-25T10:00:00Z",
    rejectionReason: null,
    rejectionComment: null,
    reactions: { ...REACTIONS_EMPTY, targetId: "post-default" },
    ...overrides,
  };
}

test("owner edits the public profile, handles validation/taken errors, uploads and removes an avatar and opens own profile", async ({
  page,
}) => {
  let currentProfile: Record<string, unknown> = {
    id: "22222222-2222-4222-8222-222222222222",
    email: "profile-owner-e2e@example.com",
    username: "user_abcdef123456",
    displayName: null,
    bio: null,
    avatar: null,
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
  const patchRequests: Array<Record<string, unknown>> = [];
  const avatarBodies: string[] = [];
  const avatarMethods: string[] = [];
  let failNextAvatar = true;

  await mockSession(page, currentProfile);
  await page.route(/\/api\/v1\/me$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed" });
      return;
    }
    await json(route, 200, currentProfile);
  });
  await page.route(/\/api\/v1\/me\/profile$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "PATCH") {
      await json(route, 405, { code: "method_not_allowed" });
      return;
    }
    const body = route.request().postDataJSON() as Record<string, unknown>;
    patchRequests.push(body);
    if (body.username === "busy.name") {
      await json(route, 409, { code: "username_taken", message: "Username is already taken" });
      return;
    }
    currentProfile = {
      ...currentProfile,
      username: String(body.username ?? "").toLowerCase(),
      displayName: String(body.displayName ?? "").trim() || null,
      bio: String(body.bio ?? "").trim() || null,
    };
    await json(route, 200, currentProfile);
  });
  await page.route(/\/api\/v1\/me\/profile\/avatar$/, async (route) => {
    if (await preflight(route)) return;
    const method = route.request().method();
    avatarMethods.push(method);
    const raw = route.request().postDataBuffer()?.toString("latin1") ?? "";
    avatarBodies.push(raw);
    if (method === "PUT") {
      if (failNextAvatar) {
        failNextAvatar = false;
        await json(route, 422, { code: "file_infected", message: "File failed the security scan" });
        return;
      }
      currentProfile = { ...currentProfile, avatar: AVATAR };
      await json(route, 200, currentProfile);
      return;
    }
    if (method === "DELETE") {
      currentProfile = { ...currentProfile, avatar: null };
      await json(route, 200, currentProfile);
      return;
    }
    await json(route, 405, { code: "method_not_allowed" });
  });
  await page.route(/\/api\/v1\/profiles\/alice\.dog$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      username: currentProfile.username,
      displayName: currentProfile.displayName,
      bio: currentProfile.bio,
      trustedPublisher: currentProfile.trustedPublisher,
      avatar: currentProfile.avatar,
      postsCount: 0,
      followersCount: 0,
      followingCount: 0,
      following: false,
      self: true,
    });
  });
  await page.route(/\/api\/v1\/profiles\/alice\.dog\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 12, offset: 0 });
  });

  await signIn(page, "profile-owner-e2e@example.com");
  await expect(page.getByRole("heading", { name: "Публичный профиль" })).toBeVisible();
  await expect(page.getByLabel("@username")).toHaveValue("user_abcdef123456");
  const usernameInput = page.getByLabel("@username");
  const displayNameInput = page.getByLabel("Отображаемое имя");
  const bioInput = page.getByLabel("О себе");
  const saveButton = page.getByRole("button", { name: "Сохранить профиль" });

  // Client-side validation blocks malformed handles without a request.
  await usernameInput.fill("bad name");
  await saveButton.click();
  await expect(page.getByText(/Укажите @username: 3–30/)).toBeVisible();
  expect(patchRequests).toHaveLength(0);

  // Server-side conflict is shown inline and keeps the form editable.
  await usernameInput.fill("busy.name");
  await saveButton.click();
  await expect(page.getByText("Этот @username уже занят. Выберите другой.")).toBeVisible();
  expect(patchRequests).toHaveLength(1);
  await expect(page.getByRole("link", { name: "Открыть мой профиль" })).toHaveAttribute(
    "href",
    "/u/user_abcdef123456",
  );

  await usernameInput.fill("Alice.Dog");
  await displayNameInput.fill("  Алиса Тестовая  ");
  await bioInput.fill("  Гуляю с собаками.\nЛюблю фото.  ");
  await saveButton.click();
  await expect(page.getByText("Публичный профиль сохранён.")).toBeVisible();
  expect(patchRequests[1]).toEqual({
    username: "alice.dog",
    displayName: "Алиса Тестовая",
    bio: "Гуляю с собаками.\nЛюблю фото.",
  });
  await expect(page.getByRole("link", { name: "Открыть мой профиль" })).toHaveAttribute(
    "href",
    "/u/alice.dog",
  );

  // Avatar upload: infected error first, retry succeeds, then delete.
  const avatarInput = page.getByLabel("Аватар профиля");
  const avatarFile = {
    name: "avatar.png",
    mimeType: "image/png",
    buffer: Buffer.from([0x89, 0x50, 0x4e, 0x47]),
  };
  await avatarInput.setInputFiles(avatarFile);
  await expect(
    page.getByText("Файл не прошёл проверку безопасности. Загрузите другой файл."),
  ).toBeVisible();
  await expect(page.getByAltText("Аватар Алиса Тестовая")).toHaveCount(0);

  await avatarInput.setInputFiles(avatarFile);
  await expect(page.getByText(/Аватар обновлён: файл проверен антивирусом/)).toBeVisible();
  await expect(page.getByAltText("Аватар Алиса Тестовая")).toBeVisible();
  expect(avatarMethods).toEqual(["PUT", "PUT"]);
  expect(avatarBodies.every((body) => body.includes("avatar.png"))).toBe(true);
  await expect(page.getByRole("button", { name: "Удалить аватар" })).toBeVisible();

  await page.getByRole("button", { name: "Удалить аватар" }).click();
  await expect(page.getByText("Аватар удалён.")).toBeVisible();
  await expect(page.getByAltText("Аватар Алиса Тестовая")).toHaveCount(0);
  expect(avatarMethods).toEqual(["PUT", "PUT", "DELETE"]);

  // Own public profile (self=true) has no follow button and offers profile editing.
  await page.getByRole("link", { name: "Открыть мой профиль" }).click();
  await expect(page).toHaveURL(/\/u\/alice\.dog$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Алиса Тестовая");
  await expect(page.getByText("@alice.dog")).toBeVisible();
  await expect(page.getByText("Это вы")).toBeVisible();
  await expect(page.getByRole("link", { name: "Редактировать профиль" })).toHaveAttribute(
    "href",
    "/profile",
  );
  await expect(page.getByRole("button", { name: "Подписаться" })).toHaveCount(0);
  await expect(page.getByText("Публикаций пока нет")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("bottom nav «Профиль» opens the owner's public profile, and edit leads to /profile", async ({
  page,
}) => {
  const ownerProfile = {
    id: "55555555-5555-4555-8555-555555555555",
    email: "profile-nav-owner-e2e@example.com",
    username: "alice.dog",
    displayName: "Алиса Тестовая",
    bio: "Гуляю с собаками.",
    avatar: null,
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

  await mockSession(page, ownerProfile);
  await page.route(/\/api\/v1\/me$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, ownerProfile);
  });
  await page.route(/\/api\/v1\/profiles\/alice\.dog$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      username: ownerProfile.username,
      displayName: ownerProfile.displayName,
      bio: ownerProfile.bio,
      trustedPublisher: ownerProfile.trustedPublisher,
      avatar: ownerProfile.avatar,
      postsCount: 0,
      followersCount: 0,
      followingCount: 0,
      following: false,
      self: true,
    });
  });
  await page.route(/\/api\/v1\/profiles\/alice\.dog\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 12, offset: 0 });
  });

  await signIn(page, ownerProfile.email);
  await expect(page).toHaveURL(/\/profile$/);

  const isDesktop = (page.viewportSize()?.width ?? 0) > 760;
  const expectedProfileHref = isDesktop ? "/u/alice.dog" : "/profile";
  const profileTab = page.getByRole("link", { name: "Профиль", exact: true });
  await expect(profileTab).toHaveAttribute("href", expectedProfileHref);
  await expect(profileTab).toHaveAttribute("aria-current", "page");

  const publicProfileLink = page.getByRole("link", { name: "Открыть мой профиль" });
  await expect(publicProfileLink).toHaveAttribute("href", "/u/alice.dog");
  await publicProfileLink.click();
  await expect(page).toHaveURL(/\/u\/alice\.dog$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Алиса Тестовая");
  await expect(page.getByText("@alice.dog")).toBeVisible();
  await expect(page.getByText("Это вы")).toBeVisible();
  const editLink = page.getByRole("link", { name: "Редактировать профиль" });
  await expect(editLink).toHaveAttribute("href", "/profile");
  await expectNoHorizontalOverflow(page);

  await editLink.click();
  await expect(page).toHaveURL(/\/profile$/);
  await expect(page.getByRole("heading", { name: "Публичный профиль" })).toBeVisible();
  await expect(profileTab).toHaveAttribute("href", expectedProfileHref);
});

test("moderator profile shows the trusted author flag automatically by role", async ({
  page,
}) => {
  const moderatorProfile = {
    id: "66666666-6666-4666-8666-666666666666",
    email: "profile-role-moderator-e2e@example.com",
    username: "mod.dog",
    displayName: "Модератор Тестовый",
    bio: null,
    avatar: null,
    city: CITY,
    locale: "ru",
    onboardingCompleted: true,
    role: "MODERATOR",
    emailVerified: true,
    phone: null,
    phoneVerified: false,
    trustedPublisher: true,
    trustedSource: "ROLE",
  };

  await mockSession(page, moderatorProfile);
  await page.route(/\/api\/v1\/me$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, moderatorProfile);
  });

  await signIn(page, moderatorProfile.email);
  await expect(page).toHaveURL(/\/profile$/);
  await expect(page.locator(".profile-phone__header .badge")).toHaveText("Доверенный автор");
  await expect(
    page.getByText(/автоматически по роли модератора\/администратора/),
  ).toBeVisible();
  await expect(
    page.getByRole("link", { name: "Профиль", exact: true }),
  ).toHaveAttribute(
    "href",
    (page.viewportSize()?.width ?? 0) > 760 ? "/u/mod.dog" : "/profile",
  );
  await expectNoHorizontalOverflow(page);
});

test("visitor sees subscriptions and city recommendations, opens the author profile and follows with error recovery", async ({
  page,
}) => {
  const viewerProfile = {
    id: "33333333-3333-4333-8333-333333333333",
    email: "profile-viewer-e2e@example.com",
    username: "viewer.one",
    displayName: "Читатель",
    bio: null,
    avatar: null,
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
  const nskAuthor = {
    username: "nsk.dog",
    displayName: "Новосибирск Гуляет",
    avatarUrl: null,
    avatarUrlExpiresAt: null,
    trustedPublisher: true,
  };
  const aliceAuthor = {
    username: "alice.dog",
    displayName: "Алиса Тестовая",
    avatarUrl: PHOTO_DATA_URL,
    avatarUrlExpiresAt: "2026-12-25T12:05:00Z",
    trustedPublisher: false,
  };
  const followingPost = feedPost({
    id: "feed-nsk-post",
    body: "Пост из подписок: зимние прогулки в Новосибирске.",
    author: nskAuthor,
    feedSource: "FOLLOWING",
    cityId: "44444444-4444-4444-8444-444444444444",
    cityName: "Новосибирск",
    reactions: { ...REACTIONS_EMPTY, targetId: "feed-nsk-post", counts: { SUPPORT: 1, PAW: 0 }, total: 1 },
  });
  const recommendedPost = feedPost({
    id: "feed-alice-post",
    body: "Городская рекомендация: маршрут для прогулки с собакой.",
    author: aliceAuthor,
    feedSource: "CITY_RECOMMENDED",
    reactions: { ...REACTIONS_EMPTY, targetId: "feed-alice-post" },
  });
  const feedRequests: URL[] = [];
  let nskProfile = {
    username: "nsk.dog",
    displayName: "Новосибирск Гуляет",
    bio: "Гуляем по городу и делимся маршрутами.",
    trustedPublisher: true,
    avatar: null,
    postsCount: 1,
    followersCount: 3,
    followingCount: 1,
    following: false,
    self: false,
  };
  const followRequests: string[] = [];
  let failFirstFollow = true;

  await mockSession(page, viewerProfile);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    feedRequests.push(url);
    await json(route, 200, {
      items: [followingPost, recommendedPost],
      total: 2,
      limit: Number(url.searchParams.get("limit") ?? "10"),
      offset: Number(url.searchParams.get("offset") ?? "0"),
    });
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
  await page.route(/\/api\/v1\/profiles\/nsk\.dog$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, nskProfile);
  });
  await page.route(/\/api\/v1\/profiles\/nsk\.dog\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      items: [followingPost],
      total: 1,
      limit: 12,
      offset: 0,
    });
  });
  await page.route(/\/api\/v1\/profiles\/nsk\.dog\/follow$/, async (route) => {
    if (await preflight(route)) return;
    const method = route.request().method();
    followRequests.push(method);
    if (method === "POST" && failFirstFollow) {
      failFirstFollow = false;
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    if (method === "POST") {
      nskProfile = { ...nskProfile, following: true, followersCount: 4 };
      await json(route, 200, { following: true, followersCount: 4, followingCount: 1 });
      return;
    }
    if (method === "DELETE") {
      nskProfile = { ...nskProfile, following: false, followersCount: 3 };
      await json(route, 200, { following: false, followersCount: 3, followingCount: 1 });
      return;
    }
    await json(route, 405, { code: "method_not_allowed" });
  });

  await signIn(page, "profile-viewer-e2e@example.com");
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);
  await expect
    .poll(() => feedRequests.some((url) => url.searchParams.get("feed") === "for-you"))
    .toBe(true);
  const feedRequest = feedRequests.find((url) => url.searchParams.get("feed") === "for-you");
  expect(feedRequest?.searchParams.get("cityId")).toBeNull();

  const feed = page.getByRole("region", { name: "Лента города Москва" });
  const followingCard = feed.locator("article.post-card").filter({ hasText: followingPost.body });
  const recommendedCard = feed.locator("article.post-card").filter({ hasText: recommendedPost.body });
  await expect(followingCard).toContainText("Подписки");
  await expect(followingCard).toContainText("Новосибирск Гуляет");
  await expect(followingCard).toContainText("@nsk.dog");
  await expect(followingCard).toContainText("Доверенный автор");
  await expect(followingCard.getByRole("link", { name: "Профиль автора Новосибирск Гуляет" })).toHaveAttribute(
    "href",
    "/u/nsk.dog",
  );
  await expect(recommendedCard).toContainText("Рекомендации города");
  await expect(recommendedCard).toContainText("Алиса Тестовая");
  await expect(recommendedCard.getByAltText("Аватар Алиса Тестовая")).toBeVisible();
  await expect(
    recommendedCard.getByRole("link", { name: "Профиль автора Алиса Тестовая" }),
  ).toHaveAttribute("href", "/u/alice.dog");

  await followingCard.getByRole("link", { name: "Профиль автора Новосибирск Гуляет" }).click();
  await expect(page).toHaveURL(/\/u\/nsk\.dog$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Новосибирск Гуляет");
  await expect(page.getByText("@nsk.dog")).toBeVisible();
  await expect(page.getByText("Доверенный автор")).toBeVisible();
  await expect(page.getByText(nskProfile.bio)).toBeVisible();
  const stats = page.locator(".author-profile__stats");
  await expect(stats.locator("div").filter({ hasText: "Публикаций" }).locator("dd")).toHaveText("1");
  await expect(stats.locator("div").filter({ hasText: "Подписчиков" }).locator("dd")).toHaveText("3");
  await expect(stats.locator("div").filter({ hasText: "Подписок" }).locator("dd")).toHaveText("1");
  await expect(page.getByText(followingPost.body)).toBeVisible();
  await expect(page.getByRole("link", { name: "Редактировать профиль" })).toHaveCount(0);

  const followButton = page.getByRole("button", { name: "Подписаться" });
  await followButton.click();
  await expect(page.getByText("Не удалось выполнить запрос. Попробуйте ещё раз.")).toBeVisible();
  await expect(page.getByRole("button", { name: "Подписаться" })).toBeVisible();
  await expect(stats.locator("div").filter({ hasText: "Подписчиков" }).locator("dd")).toHaveText("3");

  await page.getByRole("button", { name: "Подписаться" }).click();
  await expect(
    page.getByText("Вы подписались на @nsk.dog. Публикации автора появятся в разделе «Подписки» вашей ленты."),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: "Отписаться" })).toBeVisible();
  await expect(stats.locator("div").filter({ hasText: "Подписчиков" }).locator("dd")).toHaveText("4");

  await page.getByRole("button", { name: "Отписаться" }).click();
  await expect(page.getByText("Вы отписались от @nsk.dog.")).toBeVisible();
  await expect(page.getByRole("button", { name: "Подписаться" })).toBeVisible();
  await expect(stats.locator("div").filter({ hasText: "Подписчиков" }).locator("dd")).toHaveText("3");
  expect(followRequests).toEqual(["POST", "POST", "DELETE"]);
  await expectNoHorizontalOverflow(page);
});

test("guest opens a public author profile, sees published posts and a login follow CTA", async ({
  page,
}) => {
  const author = {
    username: "alice.dog",
    displayName: "Алиса Тестовая",
    bio: "Гуляю с собаками и рассказываю о парках.",
    trustedPublisher: false,
    avatar: AVATAR,
    postsCount: 1,
    followersCount: 2,
    followingCount: 0,
    following: false,
    self: false,
  };
  const post = feedPost({
    id: "profile-guest-post",
    body: "Опубликованный пост в публичном профиле автора.",
    photos: [
      {
        id: "profile-guest-photo",
        mimeType: "image/png",
        sizeBytes: 68,
        createdAt: "2026-12-25T10:00:01Z",
        downloadUrl: PHOTO_DATA_URL,
        downloadUrlExpiresAt: "2026-12-25T10:05:01Z",
      },
    ],
    author: {
      username: "alice.dog",
      displayName: "Алиса Тестовая",
      avatarUrl: AVATAR.downloadUrl,
      avatarUrlExpiresAt: AVATAR.downloadUrlExpiresAt,
      trustedPublisher: false,
    },
  });
  await page.route(/\/api\/v1\/profiles\/alice\.dog$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, author);
  });
  await page.route(/\/api\/v1\/profiles\/alice\.dog\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [post], total: 1, limit: 12, offset: 0 });
  });

  await page.goto("/u/alice.dog");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Алиса Тестовая");
  await expect(page.getByText("@alice.dog")).toBeVisible();
  await expect(page.getByText(author.bio)).toBeVisible();
  await expect(page.getByAltText("Аватар Алиса Тестовая")).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти, чтобы подписаться" })).toHaveAttribute(
    "href",
    "/login?next=%2Fu%2Falice.dog",
  );
  await expect(page.getByRole("button", { name: "Подписаться" })).toHaveCount(0);
  await expect(page.getByText(post.body)).toBeVisible();
  await expect(page.getByAltText("Фото публикации в профиле 1")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});
