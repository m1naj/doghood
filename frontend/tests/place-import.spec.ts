import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P3-2 ADMIN-only import of real place candidates.
// Every place/source below is an explicitly synthetic mock; none of these
// records are shipped, seeded or claimed to be real organizations.

const CITY = {
  id: "ff927158-43a8-50eb-8d04-f3b21d98f67b",
  name: "Новосибирск",
  region: "Новосибирская область",
  countryCode: "RU",
  timeZone: "Asia/Novosibirsk",
  demo: false,
  isLaunchCity: true,
  centerLat: 55.0302,
  centerLon: 82.9204,
};

const ADMIN_PROFILE = {
  id: "import-admin-e2e-id",
  email: "import-admin-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "ADMIN",
  emailVerified: true,
};

const OWNER_PROFILE = {
  id: "import-owner-e2e-id",
  email: "import-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const SOURCE_NAME = "Синтетический источник (Playwright-мок)";
const SOURCE_REFERENCE = "https://example.test/datasets/p3-2-playwright-mock";

const IMPORTED_PLACES = [
  {
    name: "Импорт-мок: клиника (синтетика)",
    categorySlug: "clinic",
    address: "ул. Моковая, 1 (синтетика)",
    lat: 55.0302,
    lon: 82.9204,
    description: "Синтетическое описание для проверки импорта (мок).",
    website: "https://example.test/mock-clinic",
  },
  {
    name: "Импорт-мок: парк (синтетика)",
    categorySlug: "park",
    address: "ул. Моковая, 2 (синтетика)",
    lat: 55.031,
    lon: 82.921,
  },
  {
    name: "  импорт-мок: КЛИНИКА (синтетика)  ",
    categorySlug: "clinic",
    address: "  УЛ. МОКОВАЯ, 1 (СИНТЕТИКА)  ",
    lat: 55.0302,
    lon: 82.9204,
  },
];

const CATEGORY = {
  id: "c0000000-0000-4000-8000-000000000006",
  slug: "clinic",
  name: "Ветеринарные клиники",
};

const IMPORTED_SUGGESTION_ITEM = {
  type: "PLACE_SUGGESTION",
  id: "suggestion-import-mock-1",
  createdAt: "2026-12-26T10:00:00Z",
  place: {
    placeId: "place-import-mock-1",
    category: CATEGORY,
    name: "Импорт-мок: клиника (синтетика)",
    address: "ул. Моковая, 1 (синтетика)",
    lat: 55.0302,
    lon: 82.9204,
    description: "Синтетическое описание для проверки импорта (мок).",
    visitingRules: null,
    phone: null,
    website: "https://example.test/mock-clinic",
    openingHours: null,
    sourceName: SOURCE_NAME,
    sourceReference: SOURCE_REFERENCE,
  },
  review: null,
  lostPet: null,
  communityPost: null,
  communityComment: null,
  placeComment: null,
  placePhoto: null,
  slaDueAt: "2026-12-27T10:00:00Z",
  overdue: false,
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
      token: "import-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-27T00:00:00Z",
      profile,
    });
  });
}

async function signIn(page: Page, email: string, next?: string): Promise<void> {
  await page.goto(next ? `/login?next=${encodeURIComponent(next)}` : "/login");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Войти" }).click();
}

async function mockOverview(page: Page, onCall?: () => void): Promise<void> {
  await page.route(/\/api\/v1\/admin\/overview$/, async (route) => {
    if (await preflight(route)) return;
    onCall?.();
    await json(route, 200, {
      pendingPublications: 2,
      overduePublications: 0,
      openReports: 0,
      submittedAppeals: 0,
      blockedUsers: 0,
      quarantinedFiles: 0,
    });
  });
}

async function mockEmptyReports(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/admin\/reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });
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

test("place import is ADMIN-only: guests and regular users never see the import panel", async ({
  page,
}) => {
  const importCalls: string[] = [];

  await page.goto("/admin");
  await expect(page.getByText("Нужно войти в аккаунт")).toBeVisible();
  await expect(page.getByRole("tab", { name: "Импорт мест" })).toHaveCount(0);

  await mockLogin(page, OWNER_PROFILE);
  await page.route("**/api/v1/admin/places/import", async (route) => {
    if (await preflight(route)) return;
    importCalls.push(route.request().method());
    await json(route, 403, { code: "forbidden", message: "Forbidden" });
  });

  await signIn(page, OWNER_PROFILE.email, "/admin");
  await expect(page).toHaveURL(/\/admin$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Админ-панель");
  await expect(page.getByText("Раздел только для администраторов")).toBeVisible();
  await expect(page.getByRole("tab", { name: "Импорт мест" })).toHaveCount(0);
  expect(importCalls).toHaveLength(0);
  await expectNoHorizontalOverflow(page);
});

test("admin validates, retries and imports synthetic place candidates, then moderates them in the queue", async ({
  page,
}) => {
  const importRequests: Array<{ method: string; body: unknown }> = [];
  let overviewCalls = 0;
  let queueApproved = false;
  const queueRequests: URL[] = [];
  const decisionRequests: URL[] = [];

  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page, () => {
    overviewCalls += 1;
  });
  await mockEmptyReports(page);

  await page.route("**/api/v1/admin/places/import", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    importRequests.push({
      method: route.request().method(),
      body: route.request().postDataJSON(),
    });
    if (importRequests.length === 1) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 200, {
      created: 2,
      skipped: 1,
      suggestionIds: ["suggestion-import-mock-1", "suggestion-import-mock-2"],
    });
  });

  await page.route(/\/api\/v1\/moderation\/queue(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    queueRequests.push(new URL(route.request().url()));
    const items = queueApproved ? [] : [IMPORTED_SUGGESTION_ITEM];
    await json(route, 200, {
      items,
      total: items.length,
      limit: 10,
      offset: 0,
    });
  });
  await page.route(
    /\/api\/v1\/moderation\/place-suggestions\/suggestion-import-mock-1\/approve$/,
    async (route) => {
      if (await preflight(route)) return;
      if (route.request().method() !== "POST") {
        await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
        return;
      }
      decisionRequests.push(new URL(route.request().url()));
      queueApproved = true;
      await json(route, 200, {
        type: "PLACE_SUGGESTION",
        id: "suggestion-import-mock-1",
        status: "APPROVED",
        decidedAt: "2026-12-26T12:00:00Z",
      });
    },
  );

  await signIn(page, ADMIN_PROFILE.email);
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
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть админ-панель" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть админ-панель" }).click();
  await expect(page).toHaveURL(/\/admin$/);
  await expect(page.getByRole("tab", { name: "Импорт мест" })).toBeVisible();
  await page.getByRole("tab", { name: "Импорт мест" }).click();

  // The panel explains the real-data/source policy and the expected JSON shape.
  await expect(
    page.getByRole("heading", { name: "Импорт реальных мест в пилотный город" }),
  ).toBeVisible();
  await expect(page.locator(".admin-import-intro")).toContainText(
    "только проверенные реальные",
  );
  await expect(page.locator(".admin-import-intro")).toContainText("Не придумывайте места");
  await expect(page.locator(".admin-import-intro")).toContainText("Новосибирске");
  await page.getByText("Показать формат JSON и коды категорий").click();
  await expect(page.locator(".admin-import-format pre")).toContainText('"categorySlug"');
  await expect(page.locator(".admin-import-format")).toContainText("park, dog_area, cafe");

  const sourceNameInput = page.getByLabel("Название источника", { exact: true });
  const sourceReferenceInput = page.getByLabel("Ссылка или идентификатор источника", {
    exact: true,
  });
  const placesInput = page.getByLabel("Места (JSON-массив, 1–100 записей)", {
    exact: true,
  });
  const submitButton = page.getByRole("button", { name: "Импортировать места" });
  const formError = page.locator(".admin-import-form .form-error");

  // Client-side validation never calls the API.
  await submitButton.click();
  await expect(formError).toContainText("Укажите название источника");
  expect(importRequests).toHaveLength(0);

  await sourceNameInput.fill(SOURCE_NAME);
  await submitButton.click();
  await expect(formError).toContainText("Укажите ссылку или идентификатор источника");
  expect(importRequests).toHaveLength(0);

  await sourceReferenceInput.fill(SOURCE_REFERENCE);
  await placesInput.fill("{not json");
  await submitButton.click();
  await expect(formError).toHaveText("Введите корректный JSON-массив мест.");
  expect(importRequests).toHaveLength(0);

  await placesInput.fill("[]");
  await submitButton.click();
  await expect(formError).toHaveText("Добавьте от 1 до 100 мест.");
  expect(importRequests).toHaveLength(0);

  await placesInput.fill(
    JSON.stringify([
      {
        name: "Импорт-мок: клиника (синтетика)",
        categorySlug: "clinic",
        address: "ул. Моковая, 1 (синтетика)",
        lat: 95,
        lon: 82.92,
      },
    ]),
  );
  await submitButton.click();
  await expect(formError).toContainText(
    "Место 1: координаты lat/lon должны быть числами в допустимых пределах.",
  );
  expect(importRequests).toHaveLength(0);

  // Valid synthetic payload: first attempt fails on the server, the form keeps
  // its values and the same button retries successfully.
  await sourceNameInput.fill(`  ${SOURCE_NAME}  `);
  await sourceReferenceInput.fill(`  ${SOURCE_REFERENCE}  `);
  await placesInput.fill(JSON.stringify(IMPORTED_PLACES));
  await submitButton.click();
  await expect(formError).toHaveText(
    "Не удалось выполнить запрос. Попробуйте ещё раз.",
  );
  await expect(page.locator(".admin-import-result")).toHaveCount(0);
  await expect(submitButton).toBeEnabled();
  expect(importRequests).toHaveLength(1);
  expect(importRequests[0].body).toEqual({
    sourceName: SOURCE_NAME,
    sourceReference: SOURCE_REFERENCE,
    places: [
      {
        name: "Импорт-мок: клиника (синтетика)",
        categorySlug: "clinic",
        address: "ул. Моковая, 1 (синтетика)",
        lat: 55.0302,
        lon: 82.9204,
        description: "Синтетическое описание для проверки импорта (мок).",
        website: "https://example.test/mock-clinic",
      },
      {
        name: "Импорт-мок: парк (синтетика)",
        categorySlug: "park",
        address: "ул. Моковая, 2 (синтетика)",
        lat: 55.031,
        lon: 82.921,
      },
      {
        name: "импорт-мок: КЛИНИКА (синтетика)",
        categorySlug: "clinic",
        address: "УЛ. МОКОВАЯ, 1 (СИНТЕТИКА)",
        lat: 55.0302,
        lon: 82.9204,
      },
    ],
  });
  await expect(sourceNameInput).toHaveValue(`  ${SOURCE_NAME}  `);

  await submitButton.click();
  const result = page.locator(".admin-import-result");
  await expect(result).toBeVisible();
  await expect(result).toContainText("Импорт завершён: создано 2, пропущено дублей 1.");
  await expect(result).toContainText("suggestion-import-mock-1");
  await expect(result).toContainText("suggestion-import-mock-2");
  await expect(result).toContainText("скрыты от пользователей");
  await expect(formError).toHaveCount(0);
  await expect(submitButton).toBeEnabled();
  expect(importRequests).toHaveLength(2);
  expect(overviewCalls).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);

  // Imported suggestions are moderated in the existing queue, which shows the
  // import source attribution but never the importing admin's identity.
  await openMainTab(page, "Профиль");
  await expect(page).toHaveURL(/\/profile$/);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть очередь модерации" }).click();
  await expect(page).toHaveURL(/\/moderation$/);
  await expect(queueRequests.length).toBeGreaterThanOrEqual(1);
  await expect(queueRequests[0].searchParams.get("limit")).toBe("10");

  const suggestionCard = page.locator("article.moderation-card").filter({
    hasText: "Импорт-мок: клиника (синтетика)",
  });
  await expect(suggestionCard).toBeVisible();
  await expect(suggestionCard).toContainText("Предложение места");
  await expect(suggestionCard).toContainText("Ветеринарные клиники · ул. Моковая, 1 (синтетика)");
  await expect(suggestionCard).toContainText(
    `Источник импорта: ${SOURCE_NAME} · ${SOURCE_REFERENCE}`,
  );
  await expect(suggestionCard).toContainText("сверьте название, адрес и координаты");
  await expect(suggestionCard).not.toContainText(ADMIN_PROFILE.email);
  await expect(suggestionCard).not.toContainText("import-admin-e2e-id");

  await suggestionCard.getByRole("button", { name: "Одобрить и проверить" }).click();
  await expect(
    page.getByText("Предложение места одобрено и опубликовано как проверенное модератором."),
  ).toBeVisible();
  await expect(suggestionCard).toHaveCount(0);
  await expect(page.getByText("Очередь пуста")).toBeVisible();
  expect(decisionRequests).toHaveLength(1);
  expect(decisionRequests[0].toString()).toMatch(
    /\/api\/v1\/moderation\/place-suggestions\/suggestion-import-mock-1\/approve$/,
  );
  await expectNoHorizontalOverflow(page);
});
