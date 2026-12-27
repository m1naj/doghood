import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for the P1-2 family access UI.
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

const OWNER_PROFILE = {
  id: "owner-user-1",
  email: "family-owner@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const MEMBER_PROFILE = {
  id: "member-user-1",
  email: "relative@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const SHARED_DOG = {
  id: "shared-dog-1",
  name: "Рекс",
  breed: "Метис",
  birthDate: null,
  sex: "MALE",
  notes: "Заметки семьи о характере",
  publicProfile: false,
  photo: null,
  createdAt: "2026-12-20T10:00:00Z",
  updatedAt: "2026-12-20T10:00:00Z",
  accessRole: "MEMBER",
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

async function mockLogin(page: Page, profile: typeof OWNER_PROFILE): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "family-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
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
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("owner invites, changes role, revokes invitation and removes a family member", async ({
  page,
}) => {
  let members = [
    {
      userId: "member-1",
      email: "relative@example.com",
      role: "FAMILY_ADMIN",
      joinedAt: "2026-12-20T10:00:00Z",
    },
  ];
  type MockInvitation = {
    id: string;
    email: string;
    role: string;
    status: string;
    createdAt: string;
    expiresAt: string;
    respondedAt: string | null;
  };
  let invitations: MockInvitation[] = [
    {
      id: "inv-1",
      email: "pending@example.com",
      role: "MEMBER",
      status: "PENDING",
      createdAt: "2026-12-21T10:00:00Z",
      expiresAt: "2026-12-28T10:00:00Z",
      respondedAt: null,
    },
  ];
  const createdInvites: Array<Record<string, unknown>> = [];
  const roleChanges: Array<Record<string, unknown>> = [];
  const revokedIds: string[] = [];
  const removedIds: string[] = [];

  await mockLogin(page, OWNER_PROFILE);
  await page.route(/\/api\/v1\/household(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { members, invitations, sharedWithMe: [] });
  });
  await page.route("**/api/v1/household/invitations", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as { email: string; role: string };
    createdInvites.push(body);
    const created = {
      id: "inv-new",
      email: body.email,
      role: body.role,
      status: "PENDING",
      createdAt: "2026-12-24T10:00:00Z",
      expiresAt: "2026-12-31T10:00:00Z",
      respondedAt: null,
    };
    invitations = [created, ...invitations];
    await json(route, 201, created);
  });
  await page.route("**/api/v1/household/invitations/inv-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "DELETE") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    revokedIds.push("inv-1");
    invitations = invitations.map((item) =>
      item.id === "inv-1"
        ? { ...item, status: "REVOKED", respondedAt: "2026-12-24T11:00:00Z" }
        : item,
    );
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
  });
  await page.route("**/api/v1/household/members/member-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "PATCH") {
      const body = route.request().postDataJSON() as { role: string };
      roleChanges.push(body);
      members = members.map((item) =>
        item.userId === "member-1" ? { ...item, role: body.role } : item,
      );
      await json(route, 200, members.find((item) => item.userId === "member-1"));
      return;
    }
    if (route.request().method() === "DELETE") {
      removedIds.push("member-1");
      members = members.filter((item) => item.userId !== "member-1");
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await signIn(page, OWNER_PROFILE.email);
  await expect(page.getByRole("link", { name: "Открыть семью и доступ" })).toBeVisible();
  await page.getByRole("link", { name: "Открыть семью и доступ" }).click();
  await expect(page).toHaveURL(/\/family$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Семья и доступ");

  // Existing member: change role and remove with explicit confirmation.
  const memberCard = page.getByRole("article", { name: "Участник семьи relative@example.com" });
  await expect(memberCard).toContainText("relative@example.com");
  await expect(memberCard).toContainText("Семейный администратор");
  await memberCard.getByRole("button", { name: "Сделать участником" }).click();
  await expect(
    page.getByText("Роль relative@example.com изменена: Участник."),
  ).toBeVisible();
  await expect(memberCard).toContainText("Участник");
  expect(roleChanges).toEqual([{ role: "MEMBER" }]);

  await memberCard.getByRole("button", { name: "Удалить из семьи" }).click();
  await expect(memberCard.getByRole("button", { name: "Да, удалить из семьи" })).toBeVisible();
  await memberCard.getByRole("button", { name: "Да, удалить из семьи" }).click();
  await expect(
    page.getByText("relative@example.com больше не имеет доступа к вашим собакам."),
  ).toBeVisible();
  await expect(page.getByText("В семье пока никого нет")).toBeVisible();
  expect(removedIds).toEqual(["member-1"]);

  // Invite a new member; the list refreshes from the server.
  await page.getByLabel("Email приглашённого").fill("new-relative@example.com");
  await page.getByLabel("Роль").selectOption("FAMILY_ADMIN");
  await page.getByRole("button", { name: "Пригласить", exact: true }).click();
  await expect(page.getByText(/Приглашение отправлено на new-relative@example\.com/)).toBeVisible();
  expect(createdInvites).toEqual([{ email: "new-relative@example.com", role: "FAMILY_ADMIN" }]);
  const newInvitationCard = page.getByRole("article", {
    name: "Приглашение для new-relative@example.com",
  });
  await expect(newInvitationCard).toContainText("Ожидает ответа");
  await expect(newInvitationCard).toContainText("Семейный администратор");

  // Revoke a pending invitation.
  const pendingCard = page.getByRole("article", {
    name: "Приглашение для pending@example.com",
  });
  await pendingCard.getByRole("button", { name: "Отозвать приглашение" }).click();
  await expect(page.getByText("Приглашение для pending@example.com отозвано.")).toBeVisible();
  await expect(pendingCard).toContainText("Отозвано");
  await expect(pendingCard.getByRole("button", { name: "Отозвать приглашение" })).toHaveCount(0);
  expect(revokedIds).toEqual(["inv-1"]);

  await expect(page.getByText("Вас пока не приглашали в другие семьи.")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("invited user signs in from the email link, accepts and sees shared dog as read-only member", async ({
  page,
}) => {
  const inviteToken = "invite-token-1";
  let accepted = false;

  await mockLogin(page, MEMBER_PROFILE);
  await page.route(`**/api/v1/household/invitations/${inviteToken}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      ownerEmail: "family-owner@example.com",
      role: "MEMBER",
      status: "PENDING",
      expiresAt: "2026-12-31T10:00:00Z",
    });
  });
  await page.route(`**/api/v1/household/invitations/${inviteToken}/accept`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    accepted = true;
    await json(route, 200, {
      ownerId: "owner-user-1",
      ownerEmail: "family-owner@example.com",
      role: "MEMBER",
      joinedAt: "2026-12-24T10:00:00Z",
    });
  });
  await page.route(/\/api\/v1\/household(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      members: [],
      invitations: [],
      sharedWithMe: accepted
        ? [
            {
              ownerId: "owner-user-1",
              ownerEmail: "family-owner@example.com",
              role: "MEMBER",
              joinedAt: "2026-12-24T10:00:00Z",
            },
          ]
        : [],
    });
  });
  await page.route(/\/api\/v1\/dogs(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [SHARED_DOG]);
  });
  await page.route("**/api/v1/dogs/shared-dog-1", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, SHARED_DOG);
  });
  await page.route("**/api/v1/dogs/shared-dog-1/health-events", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, []);
  });

  // Guest opens the email link: the login link keeps a safe next path back.
  await page.goto(`/family?invite=${inviteToken}`);
  const inviteSection = page.locator("section.family-invite");
  await expect(inviteSection.getByRole("heading", { name: "Приглашение в семью" })).toBeVisible();
  const loginLink = inviteSection.getByRole("link", { name: "Войти" });
  await expect(loginLink).toHaveAttribute(
    "href",
    `/login?next=${encodeURIComponent(`/family?invite=${inviteToken}`)}`,
  );
  await loginLink.click();
  await expect(page).toHaveURL(/\/login\?next=/);
  await page.getByLabel("Email").fill(MEMBER_PROFILE.email);
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Войти" }).click();

  await expect(page).toHaveURL(new RegExp(`/family\\?invite=${inviteToken}$`));
  await expect(
    page.getByText(/family-owner@example\.com приглашает вас в семейный доступ/),
  ).toBeVisible();
  await expect(page.getByText(/с ролью «Участник»/)).toBeVisible();
  await page.getByRole("button", { name: "Принять приглашение" }).click();
  await expect(page).toHaveURL(/\/family$/);
  await expect(
    page.getByText("Приглашение принято: вам открыт доступ к собакам family-owner@example.com."),
  ).toBeVisible();
  await expect(page.getByRole("heading", { name: "Доступ, открытый мне" })).toBeVisible();
  await expect(
    page.getByRole("article", { name: "Семья family-owner@example.com" }),
  ).toContainText("Участник");

  // Shared dog appears in the list and opens in read-only mode.
  await openMainTab(page, "Собака");
  await expect(page).toHaveURL(/\/dog$/);
  const sharedCard = page.locator("article.dog-card").filter({ hasText: "Рекс" });
  await expect(sharedCard).toContainText("Участник семьи");
  await sharedCard.getByRole("link", { name: "Открыть" }).click();
  await expect(page).toHaveURL(/\/dog\/shared-dog-1$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Рекс");
  await expect(page.getByText(/Общий доступ семьи: Участник\./)).toBeVisible();
  await expect(
    page.getByText(/Режим только чтения: можно смотреть профиль, медкарту и напоминания/),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: "Удалить профиль собаки" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Показывать другим" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Сохранить" })).toHaveCount(0);
  await expect(page.getByLabel("Выбрать фото")).toHaveCount(0);
  await expect(page.getByText("Заметки семьи о характере")).toBeVisible();

  await page.getByRole("link", { name: "Здоровье" }).click();
  await expect(page).toHaveURL(/\/dog\/shared-dog-1\/health$/);
  await expect(page.getByRole("heading", { name: "Журнал пока пуст" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Добавить в журнал" })).toHaveCount(0);
  await expect(page.getByText(/режим только чтения/)).toBeVisible();
  await expectNoHorizontalOverflow(page);
});
