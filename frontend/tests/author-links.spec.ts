import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P2-11 public author links outside community.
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

const PLACE_ID = "e0000000-0000-4000-8000-000000000211";
const PLACE = {
  id: PLACE_ID,
  category: { id: "c0000000-0000-4000-8000-000000000001", slug: "park", name: "Парки" },
  name: "Парк авторских ссылок (мок)",
  address: "Тестовый адрес (мок), 211",
  lat: 55.76,
  lon: 37.63,
  distanceMeters: 900,
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-01T10:00:00Z",
  description: "Синтетическая карточка места для проверки авторских ссылок.",
  visitingRules: "Тестовые правила: только на поводке",
  phone: null,
  website: null,
  openingHours: null,
  source: "MODERATOR_IMPORT",
  attributes: [],
  createdAt: "2026-12-01T10:00:00Z",
  updatedAt: "2026-12-01T10:00:00Z",
};

const ALICE_AUTHOR = {
  username: "alice.reviews",
  displayName: "Алиса Отзывная",
  avatarUrl: null,
  avatarUrlExpiresAt: null,
  trustedPublisher: false,
};

const BORIS_AUTHOR = {
  username: "bob.comments",
  displayName: "Борис Комментатор",
  avatarUrl: null,
  avatarUrlExpiresAt: null,
  trustedPublisher: true,
};

const CAROL_AUTHOR = {
  username: "carol.lost",
  displayName: "Кэрол Потеряшкина",
  avatarUrl: null,
  avatarUrlExpiresAt: null,
  trustedPublisher: false,
};

const DAVE_AUTHOR = {
  username: "dave.dogs",
  displayName: "Дмитрий Собачник",
  avatarUrl: null,
  avatarUrlExpiresAt: null,
  trustedPublisher: false,
};

const REVIEW_WITH_AUTHOR = {
  id: "author-link-review-1",
  placeId: PLACE_ID,
  rating: 5,
  text: "Отличная площадка для прогулок с собакой, есть ограждение.",
  moderationStatus: "PUBLISHED",
  createdAt: "2026-12-25T10:00:00Z",
  updatedAt: "2026-12-25T10:05:00Z",
  rejectionReason: null,
  rejectionComment: null,
  author: ALICE_AUTHOR,
};

const LEGACY_REVIEW = {
  id: "author-link-review-legacy",
  placeId: PLACE_ID,
  rating: 4,
  text: "Старый отзыв без публичной сводки автора.",
  moderationStatus: "PUBLISHED",
  createdAt: "2026-12-24T10:00:00Z",
  updatedAt: "2026-12-24T10:05:00Z",
  rejectionReason: null,
  rejectionComment: null,
};

const COMMENT_WITH_AUTHOR = {
  id: "author-link-comment-1",
  placeId: PLACE_ID,
  body: "Подтверждаю: утром здесь мало людей и много собак.",
  moderationStatus: "PUBLISHED",
  createdAt: "2026-12-25T11:00:00Z",
  updatedAt: "2026-12-25T11:00:00Z",
  publishedAt: "2026-12-25T11:00:00Z",
  moderatedAt: null,
  rejectionReason: null,
  rejectionComment: null,
  autoPublished: true,
  author: BORIS_AUTHOR,
};

const LEGACY_COMMENT = {
  id: "author-link-comment-legacy",
  placeId: PLACE_ID,
  body: "Старый комментарий без публичной сводки автора.",
  moderationStatus: "PUBLISHED",
  createdAt: "2026-12-24T11:00:00Z",
  updatedAt: "2026-12-24T11:00:00Z",
  publishedAt: "2026-12-24T11:05:00Z",
  moderatedAt: "2026-12-24T11:05:00Z",
  rejectionReason: null,
  rejectionComment: null,
  autoPublished: false,
};

const LOST_WITH_AUTHOR = {
  id: "author-link-lost-1",
  reportType: "LOST",
  status: "ACTIVE",
  petName: "Лина",
  description: "Пропала рыжая собака в ошейнике, очень ласковая, отзывается на кличку.",
  approximateArea: "Парк у дома, центральный вход",
  approxLat: 55.75,
  approxLon: 37.62,
  cityId: CITY.id,
  cityName: CITY.name,
  dog: null,
  photo: null,
  author: CAROL_AUTHOR,
  createdAt: "2026-12-25T09:00:00Z",
  updatedAt: "2026-12-25T09:05:00Z",
  publishedAt: "2026-12-25T09:05:00Z",
  expiresAt: "2027-01-24T09:05:00Z",
  closedAt: null,
  extendedAt: null,
  moderatedAt: "2026-12-25T09:05:00Z",
  rejectionReason: null,
  rejectionComment: null,
  autoPublished: false,
};

const LOST_LEGACY = {
  ...LOST_WITH_AUTHOR,
  id: "author-link-lost-legacy",
  petName: "Старое объявление",
  description: "Старое объявление без публичной сводки автора, но с описанием.",
  createdAt: "2026-12-24T09:00:00Z",
  updatedAt: "2026-12-24T09:05:00Z",
  publishedAt: "2026-12-24T09:05:00Z",
  author: undefined,
};

const DOG_WITH_AUTHOR = {
  id: "author-link-dog-1",
  name: "Рекс",
  breed: "Корги",
  sex: "MALE",
  ageMonths: 27,
  photo: null,
  author: DAVE_AUTHOR,
};

const DOG_LEGACY = {
  id: "author-link-dog-legacy",
  name: "Лайка",
  breed: null,
  sex: "FEMALE",
  ageMonths: null,
  photo: null,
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

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

async function mockCities(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [CITY]);
  });
}

async function selectMoscow(page: Page): Promise<void> {
  await page.getByRole("button", { name: "Москва", exact: true }).click();
  await expect(page.getByText("Выбран город: Москва.")).toBeVisible();
}

test("guest sees author links on place reviews and comments, neutral fallback and can open a profile", async ({
  page,
}) => {
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [CITY]);
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}$`), async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, PLACE);
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/reviews(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    const items = [REVIEW_WITH_AUTHOR, LEGACY_REVIEW];
    await json(route, 200, {
      items,
      total: items.length,
      averageRating: 4.5,
      limit: 5,
      offset: 0,
    });
  });
  await page.route(new RegExp(`/api/v1/places/${PLACE_ID}/comments(\\?.*)?$`), async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const items = [COMMENT_WITH_AUTHOR, LEGACY_COMMENT];
    await json(route, 200, { items, total: items.length, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/profiles\/alice\.reviews$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      username: "alice.reviews",
      displayName: "Алиса Отзывная",
      bio: "Гуляю с собаками и проверяю площадки.",
      trustedPublisher: false,
      avatar: null,
      postsCount: 0,
      followersCount: 2,
      followingCount: 1,
      following: false,
      self: false,
    });
  });
  await page.route(/\/api\/v1\/profiles\/alice\.reviews\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 12, offset: 0 });
  });

  await page.goto(`/places/${PLACE_ID}`);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(PLACE.name);

  const reviewWithAuthor = page
    .locator(".review-card")
    .filter({ hasText: REVIEW_WITH_AUTHOR.text });
  const reviewAuthorLink = reviewWithAuthor.getByRole("link", {
    name: "Профиль автора Алиса Отзывная",
  });
  await expect(reviewAuthorLink).toBeVisible();
  await expect(reviewAuthorLink).toHaveAttribute("href", "/u/alice.reviews");
  await expect(reviewAuthorLink).toContainText("Алиса Отзывная");
  await expect(reviewAuthorLink).toContainText("@alice.reviews");
  await expect(reviewAuthorLink.getByText("Доверенный автор")).toHaveCount(0);

  const legacyReview = page.locator(".review-card").filter({ hasText: LEGACY_REVIEW.text });
  await expect(legacyReview.getByText("Пользователь Doghood")).toBeVisible();
  await expect(legacyReview.getByRole("link", { name: /Профиль автора/ })).toHaveCount(0);

  const commentWithAuthor = page
    .locator("li.comment-item")
    .filter({ hasText: COMMENT_WITH_AUTHOR.body });
  const commentAuthorLink = commentWithAuthor.getByRole("link", {
    name: "Профиль автора Борис Комментатор",
  });
  await expect(commentAuthorLink).toBeVisible();
  await expect(commentAuthorLink).toHaveAttribute("href", "/u/bob.comments");
  await expect(commentAuthorLink.getByText("Доверенный автор")).toBeVisible();

  const legacyComment = page
    .locator("li.comment-item")
    .filter({ hasText: LEGACY_COMMENT.body });
  await expect(legacyComment.getByText("Пользователь Doghood")).toBeVisible();
  await expect(legacyComment.getByRole("link", { name: /Профиль автора/ })).toHaveCount(0);
  await expect(
    page.getByText("Войдите, чтобы комментировать.", { exact: false }),
  ).toBeVisible();
  await expectNoHorizontalOverflow(page);

  // Following the public author link opens the existing profile page.
  await reviewAuthorLink.click();
  await expect(page).toHaveURL(/\/u\/alice\.reviews$/);
  await expect(page.getByRole("heading", { level: 1 })).toContainText("Алиса Отзывная");
  await expect(page.getByText("@alice.reviews").first()).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("guest sees author links on lost-pet cards and public dog directory/card with fallbacks", async ({
  page,
}) => {
  await mockCities(page);
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const items = [LOST_WITH_AUTHOR, LOST_LEGACY];
    await json(route, 200, { items, total: items.length, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/public\/dogs(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const items = [DOG_WITH_AUTHOR, DOG_LEGACY];
    await json(route, 200, { items, total: items.length, limit: 20, offset: 0 });
  });
  await page.route(/\/api\/v1\/public\/dogs\/author-link-dog-1$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, DOG_WITH_AUTHOR);
  });

  await page.goto("/lost-pets");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Потеряшки");
  await selectMoscow(page);

  const lostCard = page.locator(".lost-pet-card").filter({ hasText: LOST_WITH_AUTHOR.petName });
  const lostAuthorLink = lostCard.getByRole("link", {
    name: "Профиль автора Кэрол Потеряшкина",
  });
  await expect(lostAuthorLink).toBeVisible();
  await expect(lostAuthorLink).toHaveAttribute("href", "/u/carol.lost");
  await expect(lostAuthorLink).toContainText("@carol.lost");
  await expect(lostAuthorLink.getByText("Доверенный автор")).toHaveCount(0);

  const legacyLostCard = page
    .locator(".lost-pet-card")
    .filter({ hasText: LOST_LEGACY.petName });
  await expect(legacyLostCard.getByText("Пользователь Doghood")).toBeVisible();
  await expect(legacyLostCard.getByRole("link", { name: /Профиль автора/ })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);

  await page.goto("/dogs");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Публичные карточки");
  await selectMoscow(page);

  const dogTile = page.locator(".public-dog-tile").filter({ hasText: "Рекс" });
  const dogAuthorLink = dogTile.getByRole("link", {
    name: "Профиль автора Дмитрий Собачник",
  });
  await expect(dogAuthorLink).toBeVisible();
  await expect(dogAuthorLink).toHaveAttribute("href", "/u/dave.dogs");
  const legacyDogTile = page.locator(".public-dog-tile").filter({ hasText: "Лайка" });
  await expect(legacyDogTile.getByText("Пользователь Doghood")).toBeVisible();
  await expect(legacyDogTile.getByRole("link", { name: /Профиль автора/ })).toHaveCount(0);
  await expectNoHorizontalOverflow(page);

  await dogTile.getByRole("link", { name: "Рекс", exact: true }).click();
  await expect(page).toHaveURL(/\/dogs\/author-link-dog-1$/);
  const cardAuthorLink = page.getByRole("link", {
    name: "Профиль автора Дмитрий Собачник",
  });
  await expect(cardAuthorLink).toBeVisible();
  await expect(cardAuthorLink).toHaveAttribute("href", "/u/dave.dogs");
  await expect(cardAuthorLink).toContainText("Дмитрий Собачник");
  await expect(cardAuthorLink).toContainText("@dave.dogs");
  await expectNoHorizontalOverflow(page);
});
