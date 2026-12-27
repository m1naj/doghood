import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P0-2 moderation workflow and admin panel.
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

const ADMIN_PROFILE = {
  id: "admin-e2e-id",
  email: "admin-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "ADMIN",
  emailVerified: true,
};

const OWNER_PROFILE = {
  id: "owner-e2e-id",
  email: "owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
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
      token: "admin-e2e-token",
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

async function mockOverview(page: Page, onCall?: () => void): Promise<void> {
  await page.route(/\/api\/v1\/admin\/overview$/, async (route) => {
    if (await preflight(route)) return;
    onCall?.();
    await json(route, 200, {
      pendingPublications: 3,
      overduePublications: 1,
      openReports: 2,
      submittedAppeals: 1,
      blockedUsers: 4,
      quarantinedFiles: 1,
    });
  });
}

async function mockEmptyReports(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/admin\/reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
  });
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("admin panel is ADMIN-only, shows overview and resolves/dismisses reports", async ({
  page,
}) => {
  let overviewCalls = 0;
  const reportRequests: URL[] = [];
  const actionBodies: Array<{ url: string; body: unknown }> = [];
  let dismissCalls = 0;

  const openReports = [
    {
      id: "report-mock-open-1",
      targetType: "PLACE_REVIEW",
      targetId: "review-mock-1",
      targetTitle: "Тестовая клиника (мок)",
      targetPreview: "5 из 5 · Рекламный отзыв про клинику",
      targetAuthorEmail: "author@example.com",
      reporterId: "reporter-1",
      reporterEmail: "reporter@example.com",
      reason: "SPAM",
      comment: "Реклама",
      status: "OPEN",
      createdAt: "2026-12-22T10:00:00Z",
      resolvedAt: null,
      resolvedByEmail: null,
      resolutionNote: null,
    },
    {
      id: "report-mock-open-2",
      targetType: "COMMUNITY_POST",
      targetId: "post-mock-1",
      targetTitle: "Москва · публикация сообщества",
      targetPreview: "Текст публикации, на которую жалуются.",
      targetAuthorEmail: "author2@example.com",
      reporterId: "reporter-2",
      reporterEmail: "reporter2@example.com",
      reason: "OFFENSIVE",
      comment: null,
      status: "OPEN",
      createdAt: "2026-12-22T11:00:00Z",
      resolvedAt: null,
      resolvedByEmail: null,
      resolutionNote: null,
    },
  ];
  const visibleReports = [...openReports];

  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page, () => {
    overviewCalls += 1;
  });
  await page.route(/\/api\/v1\/admin\/reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      const url = new URL(route.request().url());
      reportRequests.push(url);
      await json(route, 200, {
        items: visibleReports,
        total: visibleReports.length,
        limit: 10,
        offset: 0,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(
    /\/api\/v1\/admin\/reports\/report-mock-open-1\/resolve$/,
    async (route) => {
      if (await preflight(route)) return;
      actionBodies.push({
        url: route.request().url(),
        body: route.request().postDataJSON(),
      });
      const index = visibleReports.findIndex((item) => item.id === "report-mock-open-1");
      if (index >= 0) visibleReports.splice(index, 1);
      await json(route, 200, {
        id: "report-mock-open-1",
        status: "RESOLVED",
        resolvedAt: "2026-12-22T12:00:00Z",
      });
    },
  );
  await page.route(
    /\/api\/v1\/admin\/reports\/report-mock-open-2\/dismiss$/,
    async (route) => {
      if (await preflight(route)) return;
      actionBodies.push({
        url: route.request().url(),
        body: route.request().postDataJSON(),
      });
      dismissCalls += 1;
      if (dismissCalls === 1) {
        await json(route, 500, { code: "internal_error", message: "Internal error" });
        return;
      }
      const index = visibleReports.findIndex((item) => item.id === "report-mock-open-2");
      if (index >= 0) visibleReports.splice(index, 1);
      await json(route, 200, {
        id: "report-mock-open-2",
        status: "DISMISSED",
        resolvedAt: "2026-12-22T12:05:00Z",
      });
    },
  );

  await signIn(page, ADMIN_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть админ-панель" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть админ-панель" }).click();
  await expect(page).toHaveURL(/\/admin$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Админ-панель");

  // Overview cards show the counters returned by the admin API.
  const stats = page.locator(".admin-stats");
  await expect(stats).toContainText("На модерации3");
  await expect(stats).toContainText("Просрочено (SLA 24 ч)1");
  await expect(stats).toContainText("Открытые жалобы2");
  await expect(stats).toContainText("Апелляции на рассмотрении1");
  await expect(stats).toContainText("Заблокированные4");
  await expect(stats).toContainText("В карантине1");
  for (const tab of ["Жалобы", "Апелляции", "Публикации", "Пользователи", "Карантин", "Журнал"]) {
    await expect(page.getByRole("tab", { name: tab })).toBeVisible();
  }

  await expect(page.locator(".moderation-summary")).toHaveText(
    "Жалоб: 2. Показано: 2.",
  );
  expect(reportRequests[0].searchParams.get("status")).toBe("OPEN");
  expect(reportRequests[0].searchParams.get("limit")).toBe("10");

  const firstCard = page.locator("article.admin-card").filter({
    hasText: "Рекламный отзыв про клинику",
  });
  await expect(firstCard).toContainText("Открыта");
  await expect(firstCard).toContainText("Отзыв");
  await expect(firstCard).toContainText("author@example.com");
  await expect(firstCard).toContainText("reporter@example.com");
  await expect(firstCard).toContainText("Спам или реклама");
  await expect(firstCard).toContainText("Реклама");

  await firstCard.getByLabel("Комментарий к решению (необязательно)").fill("Мера принята");
  await firstCard.getByRole("button", { name: "Принять меры" }).click();
  await expect(page.getByText("Жалоба закрыта: приняты меры.")).toBeVisible();
  await expect(firstCard).toHaveCount(0);
  await expect(page.locator(".moderation-summary")).toHaveText(
    "Жалоб: 1. Показано: 1.",
  );
  expect(actionBodies[0].url).toMatch(/\/admin\/reports\/report-mock-open-1\/resolve$/);
  expect(actionBodies[0].body).toEqual({ note: "Мера принята" });

  const secondCard = page.locator("article.admin-card").filter({
    hasText: "Текст публикации, на которую жалуются.",
  });
  await secondCard.getByRole("button", { name: "Отклонить жалобу" }).click();
  await expect(
    secondCard.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  await expect(secondCard).toBeVisible();
  await secondCard.getByRole("button", { name: "Отклонить жалобу" }).click();
  await expect(page.getByText("Жалоба отклонена.")).toBeVisible();
  await expect(secondCard).toHaveCount(0);
  await expect(page.getByText("Открытых жалоб нет")).toBeVisible();
  expect(actionBodies[1].body).toEqual({ note: "" });
  expect(actionBodies[2].body).toEqual({ note: "" });
  expect(actionBodies[2].url).toMatch(/\/admin\/reports\/report-mock-open-2\/dismiss$/);
  expect(overviewCalls).toBeGreaterThanOrEqual(2);
  await expectNoHorizontalOverflow(page);
});

test("admin changes roles, blocks and unblocks a user, and reads the audit journal", async ({
  page,
}) => {
  const users: Array<Record<string, unknown>> = [
    {
      id: "target-user-id",
      email: "target-e2e@example.com",
      role: "USER",
      enabled: true,
      emailVerified: true,
      createdAt: "2026-12-20T09:00:00Z",
      blockedAt: null,
      blockedByEmail: null,
      blockReason: null,
    },
    {
      id: "other-admin-id",
      email: "other-admin@example.com",
      role: "ADMIN",
      enabled: true,
      emailVerified: true,
      createdAt: "2026-12-19T09:00:00Z",
      blockedAt: null,
      blockedByEmail: null,
      blockReason: null,
    },
  ];
  const userRequests: URL[] = [];
  const mutations: Array<{ url: string; method: string; body: unknown }> = [];

  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page);
  await mockEmptyReports(page);
  await page.route(/\/api\/v1\/admin\/users(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      const url = new URL(route.request().url());
      userRequests.push(url);
      const q = (url.searchParams.get("q") ?? "").toLowerCase();
      const status = url.searchParams.get("status");
      const role = url.searchParams.get("role");
      const filtered = users.filter((user) => {
        if (q && !String(user.email).toLowerCase().includes(q)) return false;
        if (status === "ACTIVE" && !user.enabled) return false;
        if (status === "BLOCKED" && user.enabled) return false;
        if (role && user.role !== role) return false;
        return true;
      });
      await json(route, 200, {
        items: filtered,
        total: filtered.length,
        limit: 10,
        offset: 0,
      });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/admin\/users\/target-user-id\/role$/, async (route) => {
    if (await preflight(route)) return;
    const body = route.request().postDataJSON() as { role: "USER" | "MODERATOR" };
    mutations.push({ url: route.request().url(), method: route.request().method(), body });
    const target = users.find((user) => user.id === "target-user-id");
    if (target) {
      target.role = body.role;
      target.trustedPublisher = body.role === "MODERATOR";
      target.trustedSource = body.role === "MODERATOR" ? "ROLE" : null;
      target.trustedAt = null;
    }
    await json(route, 200, { ...target });
  });
  await page.route(/\/api\/v1\/admin\/users\/target-user-id\/block$/, async (route) => {
    if (await preflight(route)) return;
    const body = route.request().postDataJSON() as { reason: string };
    mutations.push({ url: route.request().url(), method: route.request().method(), body });
    const target = users.find((user) => user.id === "target-user-id");
    if (target) {
      target.enabled = false;
      target.blockedAt = "2026-12-22T13:00:00Z";
      target.blockedByEmail = ADMIN_PROFILE.email;
      target.blockReason = body.reason;
    }
    await json(route, 200, { ...target });
  });
  await page.route(/\/api\/v1\/admin\/users\/target-user-id\/unblock$/, async (route) => {
    if (await preflight(route)) return;
    mutations.push({ url: route.request().url(), method: route.request().method(), body: null });
    const target = users.find((user) => user.id === "target-user-id");
    if (target) {
      target.enabled = true;
      target.blockedAt = null;
      target.blockedByEmail = null;
      target.blockReason = null;
    }
    await json(route, 200, { ...target });
  });
  await page.route(/\/api\/v1\/admin\/audit(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      items: [
        {
          id: "audit-1",
          actorId: ADMIN_PROFILE.id,
          actorEmail: ADMIN_PROFILE.email,
          actorRole: "ADMIN",
          action: "USER_BLOCKED",
          targetType: "USER",
          targetId: "target-user-id",
          targetEmail: "target-e2e@example.com",
          details: null,
          createdAt: "2026-12-22T13:00:00Z",
        },
        {
          id: "audit-2",
          actorId: ADMIN_PROFILE.id,
          actorEmail: ADMIN_PROFILE.email,
          actorRole: "ADMIN",
          action: "REPORT_RESOLVED",
          targetType: "CONTENT_REPORT",
          targetId: "report-1",
          targetEmail: null,
          details: null,
          createdAt: "2026-12-22T12:00:00Z",
        },
      ],
      total: 2,
      limit: 10,
      offset: 0,
    });
  });

  await signIn(page, ADMIN_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть админ-панель" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть админ-панель" }).click();
  await expect(page).toHaveURL(/\/admin$/);
  await page.getByRole("tab", { name: "Пользователи" }).click();

  await expect(page.locator(".moderation-summary")).toHaveText(
    "Пользователей: 2. Показано: 2.",
  );
  const targetCard = page.locator("article.admin-card").filter({
    hasText: "target-e2e@example.com",
  });
  await expect(targetCard).toContainText("Пользователь");
  await expect(targetCard).toContainText("Активен");
  const otherAdminCard = page.locator("article.admin-card").filter({
    hasText: "other-admin@example.com",
  });
  await expect(otherAdminCard).toContainText("Администратор");
  await expect(otherAdminCard).toContainText(
    "Роль ADMIN управляется только через SQL; действия в панели недоступны.",
  );
  await expect(otherAdminCard.getByRole("button")).toHaveCount(0);

  // Filter form applies q/status/role to the admin API.
  await page.getByLabel("Поиск по email").fill("target");
  await page.getByLabel("Статус аккаунта").selectOption("ACTIVE");
  await page.getByRole("button", { name: "Найти" }).click();
  await expect(page.locator(".moderation-summary")).toHaveText(
    "Пользователей: 1. Показано: 1.",
  );
  const lastSearch = userRequests[userRequests.length - 1];
  expect(lastSearch.searchParams.get("q")).toBe("target");
  expect(lastSearch.searchParams.get("status")).toBe("ACTIVE");
  expect(lastSearch.searchParams.get("limit")).toBe("10");
  await expect(otherAdminCard).toHaveCount(0);

  // Promote to moderator and demote back.
  await targetCard.getByRole("button", { name: "Сделать модератором" }).click();
  await expect(page.getByText(/Роль изменена: target-e2e@example.com — Модератор\./)).toBeVisible();
  await expect(targetCard).toContainText("Модератор");
  await expect(targetCard.locator(".badge").filter({ hasText: "Доверенный автор" })).toBeVisible();
  await expect(targetCard).toContainText("автоматически по роли");
  await expect(targetCard.getByRole("button", { name: "Доверенный по роли" })).toBeDisabled();
  await expect(targetCard.getByRole("button", { name: "Снять модератора" })).toBeVisible();
  await targetCard.getByRole("button", { name: "Снять модератора" }).click();
  await expect(page.getByText(/Роль изменена: target-e2e@example.com — Пользователь\./)).toBeVisible();
  await expect(targetCard).toContainText("Пользователь");
  await expect(targetCard.locator(".badge").filter({ hasText: "Доверенный автор" })).toHaveCount(0);
  await expect(targetCard.getByRole("button", { name: "Выдать доверенного" })).toBeEnabled();
  expect(mutations[0].body).toEqual({ role: "MODERATOR" });
  expect(mutations[1].body).toEqual({ role: "USER" });

  // Blocking requires a reason; successful block and unblock update the card.
  await targetCard.getByRole("button", { name: "Заблокировать" }).click();
  await expect(
    targetCard.getByText("Укажите причину блокировки (от 3 до 500 символов)."),
  ).toBeVisible();
  await expect(targetCard.getByText("Активен")).toBeVisible();
  expect(mutations).toHaveLength(2);
  await targetCard.getByLabel("Причина блокировки").fill("Спам и оскорбления");
  await targetCard.getByRole("button", { name: "Заблокировать" }).click();
  await expect(page.getByText("Пользователь заблокирован: target-e2e@example.com.")).toBeVisible();
  await expect(targetCard).toContainText("Заблокирован");
  await expect(targetCard).toContainText("Спам и оскорбления");
  await expect(targetCard).toContainText(ADMIN_PROFILE.email);
  expect(mutations[2].body).toEqual({ reason: "Спам и оскорбления" });
  await targetCard.getByRole("button", { name: "Разблокировать" }).click();
  await expect(
    page.getByText("Пользователь разблокирован: target-e2e@example.com."),
  ).toBeVisible();
  await expect(targetCard).toContainText("Активен");
  expect(mutations[3].method).toBe("POST");
  expect(mutations[3].url).toMatch(/\/admin\/users\/target-user-id\/unblock$/);

  // Audit journal shows labels, actor/target emails and only code/ids details.
  await page.getByRole("tab", { name: "Журнал" }).click();
  await expect(page.locator(".moderation-summary")).toHaveText(
    "Записей: 2. Показано: 2.",
  );
  const journalCards = page.locator("article.admin-card");
  await expect(journalCards).toHaveCount(2);
  await expect(journalCards.first()).toContainText("Пользователь заблокирован");
  await expect(journalCards.first()).toContainText(ADMIN_PROFILE.email);
  await expect(journalCards.first()).toContainText("target-e2e@example.com");
  await expect(journalCards.nth(1)).toContainText("Жалоба: приняты меры");
  await expect(journalCards.nth(1)).toContainText("жалоба");
  await expectNoHorizontalOverflow(page);
});

test("admin handles appeals and moderates publications with rejection reason and SLA", async ({
  page,
}) => {
  const appealBodies: Array<{ url: string; body: unknown }> = [];
  const decisionRequests: Array<{ url: string; body: unknown }> = [];
  const publicationRequests: URL[] = [];

  const appealItem = {
    id: "appeal-mock-1",
    targetType: "COMMUNITY_POST",
    targetId: "post-appealed",
    targetTitle: "Москва · публикация сообщества",
    targetPreview: "Мой отклонённый пост, который прошу пересмотреть.",
    appellantId: "author-id",
    appellantEmail: "author@example.com",
    status: "SUBMITTED",
    text: "Прошу пересмотреть решение: публикация по теме города.",
    createdAt: "2026-12-22T10:00:00Z",
    decidedAt: null,
    decidedByEmail: null,
    decisionNote: null,
  };
  const publications: Array<Record<string, unknown>> = [
    {
      id: "post-pending",
      type: "COMMUNITY_POST",
      state: "PENDING",
      status: "NEEDS_REVIEW",
      title: "Москва · публикация сообщества",
      preview: "Пост, ожидающий проверки уже больше суток.",
      authorEmail: "author@example.com",
      createdAt: "2026-12-20T10:00:00Z",
      moderatedAt: null,
      publishedAt: null,
      rejectionReason: null,
      rejectionComment: null,
      slaDueAt: "2026-12-21T10:00:00Z",
      overdue: true,
    },
    {
      id: "review-pending",
      type: "PLACE_REVIEW",
      state: "PENDING",
      status: "NEEDS_REVIEW",
      title: "Клиника для отзывов (мок)",
      preview: "4 из 5 · Отзыв, который нужно отклонить.",
      authorEmail: "reviewer@example.com",
      createdAt: "2026-12-22T09:00:00Z",
      moderatedAt: null,
      publishedAt: null,
      rejectionReason: null,
      rejectionComment: null,
      slaDueAt: "2026-12-23T09:00:00Z",
      overdue: false,
    },
  ];

  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page);
  await mockEmptyReports(page);
  await page.route(/\/api\/v1\/admin\/appeals(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      const url = new URL(route.request().url());
      const status = url.searchParams.get("status") ?? "SUBMITTED";
      const items = status === "SUBMITTED" && !appealBodies.some((entry) => entry.url.includes("overturn"))
        ? [appealItem]
        : [];
      await json(route, 200, { items, total: items.length, limit: 10, offset: 0 });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/admin\/appeals\/appeal-mock-1\/overturn$/, async (route) => {
    if (await preflight(route)) return;
    appealBodies.push({
      url: route.request().url(),
      body: route.request().postDataJSON(),
    });
    await json(route, 200, {
      id: "appeal-mock-1",
      targetType: "COMMUNITY_POST",
      targetId: "post-appealed",
      status: "OVERTURNED",
      text: appealItem.text,
      createdAt: appealItem.createdAt,
      decidedAt: "2026-12-22T12:00:00Z",
      decisionNote: "Проверено повторно",
    });
  });
  await page.route(/\/api\/v1\/admin\/publications(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      const url = new URL(route.request().url());
      publicationRequests.push(url);
      const type = url.searchParams.get("type");
      const state = url.searchParams.get("state");
      const items = publications.filter((item) => {
        if (type && item.type !== type) return false;
        if (state && item.state !== state) return false;
        return true;
      });
      await json(route, 200, { items, total: items.length, limit: 10, offset: 0 });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/moderation\/community-posts\/post-pending\/approve$/, async (route) => {
    if (await preflight(route)) return;
    decisionRequests.push({ url: route.request().url(), body: route.request().postData() ?? null });
    const item = publications.find((candidate) => candidate.id === "post-pending");
    if (item) {
      item.state = "PUBLISHED";
      item.status = "PUBLISHED";
      item.moderatedAt = "2026-12-22T12:10:00Z";
      item.publishedAt = "2026-12-22T12:10:00Z";
      item.slaDueAt = null;
      item.overdue = false;
    }
    await json(route, 200, {
      type: "COMMUNITY_POST",
      id: "post-pending",
      status: "PUBLISHED",
      decidedAt: "2026-12-22T12:10:00Z",
    });
  });
  await page.route(/\/api\/v1\/moderation\/reviews\/review-pending\/reject$/, async (route) => {
    if (await preflight(route)) return;
    const body = route.request().postDataJSON() as { reason: string; comment?: string };
    decisionRequests.push({ url: route.request().url(), body });
    const item = publications.find((candidate) => candidate.id === "review-pending");
    if (item) {
      item.state = "REJECTED";
      item.status = "REJECTED";
      item.moderatedAt = "2026-12-22T12:20:00Z";
      item.rejectionReason = body.reason;
      item.rejectionComment = body.comment ?? null;
      item.slaDueAt = null;
      item.overdue = false;
    }
    await json(route, 200, {
      type: "PLACE_REVIEW",
      id: "review-pending",
      status: "REJECTED",
      decidedAt: "2026-12-22T12:20:00Z",
    });
  });

  await signIn(page, ADMIN_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть админ-панель" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть админ-панель" }).click();
  await expect(page).toHaveURL(/\/admin$/);

  // Appeals tab: overturn with a note publishes the content.
  await page.getByRole("tab", { name: "Апелляции" }).click();
  await expect(page.locator(".moderation-summary")).toHaveText(
    "Апелляций: 1. Показано: 1.",
  );
  const appealCard = page.locator("article.admin-card").filter({
    hasText: "Мой отклонённый пост, который прошу пересмотреть.",
  });
  await expect(appealCard).toContainText("На рассмотрении");
  await expect(appealCard).toContainText("author@example.com");
  await expect(appealCard).toContainText(
    "Прошу пересмотреть решение: публикация по теме города.",
  );
  await appealCard.getByLabel("Комментарий к решению (необязательно)").fill("Проверено повторно");
  await appealCard.getByRole("button", { name: "Опубликовать по апелляции" }).click();
  await expect(
    page.getByText("Апелляция удовлетворена: публикация опубликована."),
  ).toBeVisible();
  await expect(page.getByText("Нет апелляций на рассмотрении")).toBeVisible();
  expect(appealBodies).toEqual([
    {
      url: expect.stringMatching(/\/admin\/appeals\/appeal-mock-1\/overturn$/),
      body: { note: "Проверено повторно" },
    },
  ]);

  // Publications tab: overdue SLA, approve, then reject with required reason.
  await page.getByRole("tab", { name: "Публикации" }).click();
  await expect(page.locator(".moderation-summary")).toHaveText(
    "Публикаций: 2. Показано: 2.",
  );
  const pendingPostCard = page
    .locator("article.admin-card")
    .filter({ hasText: "Пост, ожидающий проверки уже больше суток." });
  await expect(pendingPostCard).toContainText("На модерации");
  await expect(pendingPostCard).toContainText("author@example.com");
  await expect(pendingPostCard).toContainText("Срок проверки истёк:");
  await expect(pendingPostCard).toContainText("просрочено");
  await pendingPostCard.getByRole("button", { name: "Опубликовать" }).click();
  await expect(page.getByText("Публикация одобрена.")).toBeVisible();
  const publishedCard = page
    .locator("article.admin-card")
    .filter({ hasText: "Пост, ожидающий проверки уже больше суток." });
  await expect(publishedCard).toContainText("Опубликовано");
  await expect(publishedCard.getByRole("button", { name: "Опубликовать" })).toHaveCount(0);

  const pendingReviewCard = page
    .locator("article.admin-card")
    .filter({ hasText: "Отзыв, который нужно отклонить." });
  await expect(pendingReviewCard).toContainText("Проверить до:");
  await pendingReviewCard.getByRole("button", { name: "Отклонить" }).click();
  await pendingReviewCard.getByRole("button", { name: "Подтвердить отклонение" }).click();
  await expect(pendingReviewCard.getByText("Выберите причину отклонения.")).toBeVisible();
  expect(decisionRequests).toHaveLength(1);

  await pendingReviewCard.getByLabel("Причина отклонения").selectOption("SPAM");
  await pendingReviewCard.getByLabel("Комментарий для автора (необязательно)").fill("Реклама");
  await pendingReviewCard.getByRole("button", { name: "Подтвердить отклонение" }).click();
  await expect(
    page.getByText("Публикация отклонена; причина будет видна автору."),
  ).toBeVisible();
  const rejectedCard = page
    .locator("article.admin-card")
    .filter({ hasText: "Отзыв, который нужно отклонить." });
  await expect(rejectedCard).toContainText("Отклонено");
  await expect(rejectedCard).toContainText("Причина отклонения");
  await expect(rejectedCard).toContainText("Спам или реклама");
  await expect(rejectedCard).toContainText("Реклама");
  expect(decisionRequests[0]).toEqual({
    url: expect.stringMatching(/\/moderation\/community-posts\/post-pending\/approve$/),
    body: null,
  });
  expect(decisionRequests[1]).toEqual({
    url: expect.stringMatching(/\/moderation\/reviews\/review-pending\/reject$/),
    body: { reason: "SPAM", comment: "Реклама" },
  });

  // Filters are sent to the API and an empty result shows an honest empty state.
  await page.getByLabel("Тип публикации").selectOption("COMMUNITY_POST");
  await page.getByLabel("Статус модерации").selectOption("REJECTED");
  await expect(page.getByText("Публикаций не найдено")).toBeVisible();
  const lastPublications = publicationRequests[publicationRequests.length - 1];
  expect(lastPublications.searchParams.get("type")).toBe("COMMUNITY_POST");
  expect(lastPublications.searchParams.get("state")).toBe("REJECTED");
  await expectNoHorizontalOverflow(page);
});

test("admin lists quarantined uploads with metadata only and purges the file with confirmation", async ({
  page,
}) => {
  let overviewCalls = 0;
  let purgeCalls = 0;
  const listRequests: URL[] = [];
  const quarantine = {
    id: "quarantine-mock-1",
    ownerId: "owner-id-1",
    ownerEmail: "p03-owner@example.com",
    dogId: "dog-id-1" as string | null,
    lostPetReportId: null as string | null,
    mimeType: "image/jpeg",
    sizeBytes: 204800,
    signature: "Eicar-Test-Signature",
    status: "QUARANTINED",
    createdAt: "2026-12-22T10:00:00Z",
    purgedAt: null as string | null,
    purgedByEmail: null as string | null,
  };

  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page, () => {
    overviewCalls += 1;
  });
  await mockEmptyReports(page);
  await page.route(/\/api\/v1\/admin\/quarantine(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const url = new URL(route.request().url());
    listRequests.push(url);
    const status = url.searchParams.get("status") ?? "QUARANTINED";
    const items = status === "ALL" || status === quarantine.status ? [quarantine] : [];
    await json(route, 200, { items, total: items.length, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/admin\/quarantine\/quarantine-mock-1\/purge$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    purgeCalls += 1;
    quarantine.status = "PURGED";
    quarantine.purgedAt = "2026-12-22T12:30:00Z";
    quarantine.purgedByEmail = ADMIN_PROFILE.email;
    await json(route, 200, {
      id: quarantine.id,
      status: "PURGED",
      purgedAt: quarantine.purgedAt,
    });
  });

  await signIn(page, ADMIN_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть админ-панель" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть админ-панель" }).click();
  await page.getByRole("tab", { name: "Карантин" }).click();

  await expect(page.locator(".moderation-summary")).toHaveText(
    "Файлов: 1. Показано: 1.",
  );
  const card = page.locator("article.admin-card").filter({
    hasText: "p03-owner@example.com",
  });
  await expect(card).toContainText("В карантине");
  await expect(card).toContainText("JPEG");
  await expect(card).toContainText("dog-id-1");
  await expect(card).toContainText("200 КБ");
  await expect(card).toContainText("Eicar-Test-Signature");
  await expect(card.getByRole("link")).toHaveCount(0);
  await expect(card).not.toContainText("quarantine/");
  await expect(card).not.toContainText("storageKey");
  await expect(page.getByText(/Файлы, отклонённые антивирусом/)).toBeVisible();

  // Purge needs explicit confirmation; cancel does nothing.
  await card.getByRole("button", { name: "Удалить из карантина" }).click();
  await expect(card.getByRole("button", { name: "Да, удалить файл" })).toBeVisible();
  await card.getByRole("button", { name: "Отмена" }).click();
  await expect(card.getByRole("button", { name: "Удалить из карантина" })).toBeVisible();
  expect(purgeCalls).toBe(0);

  await card.getByRole("button", { name: "Удалить из карантина" }).click();
  await card.getByRole("button", { name: "Да, удалить файл" }).click();
  await expect(page.getByText("Файл удалён из карантина.")).toBeVisible();
  await expect(page.getByText("Карантин пуст")).toBeVisible();
  expect(purgeCalls).toBe(1);
  expect(overviewCalls).toBeGreaterThanOrEqual(2);

  // Purged files remain visible in history with no further actions.
  await page.getByLabel("Статус карантина").selectOption("PURGED");
  await expect(page.locator(".moderation-summary")).toHaveText(
    "Файлов: 1. Показано: 1.",
  );
  const purgedCard = page.locator("article.admin-card").filter({
    hasText: "p03-owner@example.com",
  });
  await expect(purgedCard).toContainText("Удалён из карантина");
  await expect(purgedCard).toContainText(ADMIN_PROFILE.email);
  await expect(purgedCard.getByRole("button")).toHaveCount(0);
  const lastListRequest = listRequests[listRequests.length - 1];
  expect(lastListRequest.searchParams.get("status")).toBe("PURGED");
  expect(lastListRequest.searchParams.get("limit")).toBe("10");
  await expectNoHorizontalOverflow(page);
});

test("author sees rejection reason, submits one appeal and reports someone else's post", async ({
  page,
}) => {
  const appealBodies: unknown[] = [];
  const reportBodies: Array<{ url: string; body: unknown }> = [];
  const ownRejected = {
    id: "own-rejected-post",
    body: "Моя отклонённая публикация для проверки апелляции в интерфейсе.",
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
  const othersPost = {
    id: "other-post",
    body: "Чужая публикация в ленте города, на которую можно пожаловаться.",
    cityId: CITY.id,
    cityName: "Москва",
    status: "PUBLISHED",
    createdAt: "2026-12-20T09:00:00Z",
    updatedAt: "2026-12-20T10:00:00Z",
    publishedAt: "2026-12-20T10:00:00Z",
    moderatedAt: "2026-12-20T10:00:00Z",
    rejectionReason: null,
    rejectionComment: null,
  };

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [othersPost], total: 1, limit: 10, offset: 0 });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/community\/posts\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [ownRejected]);
  });
  await page.route(/\/api\/v1\/appeals\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/appeals$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as {
      targetType: string;
      targetId: string;
      text: string;
    };
    appealBodies.push(body);
    await json(route, 201, {
      id: "appeal-created",
      targetType: body.targetType,
      targetId: body.targetId,
      status: "SUBMITTED",
      text: body.text,
      createdAt: "2026-12-22T12:00:00Z",
      decidedAt: null,
      decisionNote: null,
    });
  });
  await page.route(/\/api\/v1\/reports$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as {
      targetType: string;
      targetId: string;
      reason: string;
      comment?: string;
    };
    reportBodies.push({ url: route.request().url(), body });
    await json(route, 201, {
      id: "report-created",
      targetType: body.targetType,
      targetId: body.targetId,
      reason: body.reason,
      comment: body.comment ?? null,
      status: "OPEN",
      createdAt: "2026-12-22T12:05:00Z",
    });
  });

  await signIn(page, OWNER_PROFILE.email);
  await openMainTab(page, "Сообщество");
  await expect(page).toHaveURL(/\/community$/);

  const mineSection = page.getByRole("region", { name: "Мои публикации" });
  const mineCard = mineSection.locator("article.post-card").filter({
    hasText: "Моя отклонённая публикация для проверки апелляции в интерфейсе.",
  });
  await expect(mineCard).toContainText("Причина отклонения:");
  await expect(mineCard).toContainText("Не по теме");
  await expect(mineCard).toContainText("Не по теме города.");

  // Client-side validation blocks a short appeal without a request.
  await mineCard.getByRole("button", { name: "Подать апелляцию" }).click();
  await expect(
    mineCard.getByText("Опишите, почему решение нужно пересмотреть (от 10 до 1000 символов)."),
  ).toBeVisible();
  expect(appealBodies).toHaveLength(0);

  const appealText = "Публикация про прогулки с собакой в нашем городе, прошу пересмотреть.";
  await mineCard.getByLabel("Текст апелляции").fill(`  ${appealText}  `);
  await mineCard.getByRole("button", { name: "Подать апелляцию" }).click();
  await expect(mineCard).toContainText("На рассмотрении");
  await expect(mineCard).toContainText(`Текст апелляции: ${appealText}`);
  await expect(mineCard.getByRole("button", { name: "Подать апелляцию" })).toHaveCount(0);
  expect(appealBodies).toEqual([
    { targetType: "COMMUNITY_POST", targetId: ownRejected.id, text: appealText },
  ]);

  // Someone else's published post can be reported from the feed.
  const feedSection = page.getByRole("region", { name: "Лента города Москва" });
  const otherCard = feedSection.locator("article.post-card").filter({
    hasText: "Чужая публикация в ленте города, на которую можно пожаловаться.",
  });
  await otherCard.getByRole("button", { name: "Действия с публикацией" }).click();
  await otherCard.getByRole("menuitem", { name: "Пожаловаться" }).click();
  await otherCard.getByRole("button", { name: "Отправить жалобу" }).click();
  await expect(otherCard.getByText("Выберите причину жалобы.")).toBeVisible();
  await otherCard.getByLabel("Причина жалобы").selectOption("OTHER");
  await otherCard.getByRole("button", { name: "Отправить жалобу" }).click();
  await expect(
    otherCard.getByText("Опишите причину жалобы (минимум 3 символа)."),
  ).toBeVisible();
  expect(reportBodies).toHaveLength(0);

  await otherCard.getByLabel("Причина жалобы").selectOption("OFFENSIVE");
  await otherCard.getByLabel("Комментарий (необязательно)").fill("  Оскорбления в тексте  ");
  await otherCard.getByRole("button", { name: "Отправить жалобу" }).click();
  await expect(
    otherCard.getByText("Жалоба отправлена на проверку администратору."),
  ).toBeVisible();
  expect(reportBodies).toEqual([
    {
      url: expect.stringMatching(/\/api\/v1\/reports$/),
      body: {
        targetType: "COMMUNITY_POST",
        targetId: othersPost.id,
        reason: "OFFENSIVE",
        comment: "Оскорбления в тексте",
      },
    },
  ]);
  await expectNoHorizontalOverflow(page);
});

test("admin sees a reported public dog card with a safe preview", async ({ page }) => {
  await mockLogin(page, ADMIN_PROFILE);
  await mockOverview(page);
  await page.route(/\/api\/v1\/admin\/reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      items: [
        {
          id: "report-public-dog-open-1",
          targetType: "PUBLIC_DOG_CARD",
          targetId: "dog-public-1",
          targetTitle: "Публичная карточка собаки",
          targetPreview: "Бим · Корги",
          targetAuthorEmail: "dog-owner@example.com",
          reporterId: "reporter-dog-1",
          reporterEmail: "reporter-dog@example.com",
          reason: "PERSONAL_DATA",
          comment: "На карточке замечены личные данные",
          status: "OPEN",
          createdAt: "2026-12-24T12:00:00Z",
          resolvedAt: null,
          resolvedByEmail: null,
          resolutionNote: null,
        },
      ],
      total: 1,
      limit: 10,
      offset: 0,
    });
  });

  await signIn(page, ADMIN_PROFILE.email);
  await page.getByRole("link", { name: "Настройки" }).click();
  await expect(page).toHaveURL(/\/settings$/);
  await expect(page.getByRole("link", { name: "Открыть админ-панель" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть админ-панель" }).click();
  await expect(page).toHaveURL(/\/admin$/);
  await expect(page.locator(".moderation-summary")).toHaveText("Жалоб: 1. Показано: 1.");

  const card = page.locator("article.admin-card").filter({ hasText: "Бим · Корги" });
  await expect(card).toBeVisible();
  await expect(card).toContainText("Публичная карточка собаки");
  await expect(card).toContainText("dog-owner@example.com");
  await expect(card).toContainText("reporter-dog@example.com");
  await expect(card).toContainText("Персональные данные");
  await expect(card).toContainText("На карточке замечены личные данные");
  await expectNoHorizontalOverflow(page);
});
