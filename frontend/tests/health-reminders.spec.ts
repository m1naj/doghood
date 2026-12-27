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

const OWNER_PROFILE = {
  id: "22222222-2222-4222-8222-222222222222",
  email: "journal-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
};

const DOG_ID = "33333333-3333-4333-8333-333333333333";

const BASE_DOG = {
  id: DOG_ID,
  name: "Рекс",
  breed: "Метис",
  birthDate: "2023-04-01",
  sex: "MALE",
  notes: "Любит мяч",
  publicProfile: false,
  photo: null as null | {
    id: string;
    mimeType: string;
    sizeBytes: number;
    createdAt: string;
    downloadUrl: string;
    downloadUrlExpiresAt: string;
  },
  createdAt: "2026-12-21T10:00:00Z",
  updatedAt: "2026-12-21T10:00:00Z",
};

const PHOTO = {
  id: "44444444-4444-4444-8444-444444444444",
  mimeType: "image/png",
  sizeBytes: 24,
  createdAt: "2026-12-22T10:00:00Z",
  downloadUrl: "https://storage.example.test/doghood-private/profile/avatar.png?X-Amz-Expires=300",
  downloadUrlExpiresAt: "2026-12-22T10:05:00Z",
};

const HEALTH_ATTACHMENT = {
  id: "55555555-5555-4555-8555-555555555555",
  mimeType: "application/pdf",
  sizeBytes: 512,
  createdAt: "2026-12-22T10:10:00Z",
  downloadUrl: "https://storage.example.test/doghood-private/health/vaccine.pdf?X-Amz-Expires=300",
  downloadUrlExpiresAt: "2026-12-22T10:15:00Z",
};

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization,content-type",
  "Access-Control-Allow-Methods": "GET,POST,PUT,PATCH,DELETE,OPTIONS",
};

type MockRoute = Route;

async function preflight(route: MockRoute): Promise<boolean> {
  if (route.request().method() === "OPTIONS") {
    await route.fulfill({ status: 204, headers: CORS_HEADERS });
    return true;
  }
  return false;
}

async function json(route: MockRoute, status: number, body: unknown): Promise<void> {
  await route.fulfill({
    status,
    headers: CORS_HEADERS,
    contentType: "application/json",
    body: JSON.stringify(body),
  });
}

function todayLocalIso(): string {
  const now = new Date();
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 10);
}

async function mockLogin(page: Page): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      token: "journal-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile: OWNER_PROFILE,
    });
  });
}

async function signIn(page: Page): Promise<void> {
  await page.goto("/login");
  await page.getByLabel("Email").fill(OWNER_PROFILE.email);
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

async function openOwnerDog(page: Page): Promise<void> {
  await page.getByRole("link", { name: "Собака" }).click();
  await expect(page).toHaveURL(/\/dog$/);
  await page.getByRole("link", { name: "Открыть" }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}$`));
}

test("owner keeps health journal with attachment and recurring reminders, home shows nearest", async ({
  page,
}) => {
  const events = [
    // Kept empty initially: the test creates the first record through the UI.
  ] as Array<Record<string, unknown>>;
  const reminders = [] as Array<Record<string, unknown>>;
  let reminderRequest: Record<string, unknown> | null = null;
  const reminderId = "66666666-6666-4666-8666-666666666666";
  const eventId = "77777777-7777-4777-8777-777777777777";

  const MEMBER_ID = "99999999-9999-4999-8999-999999999999";
  await mockLogin(page);
  await page.route("**/api/v1/household", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      members: [
        {
          userId: MEMBER_ID,
          email: "member@example.com",
          role: "MEMBER",
          joinedAt: "2026-12-20T10:00:00Z",
        },
      ],
      invitations: [],
      sharedWithMe: [],
    });
  });
  await page.route(`**/api/v1/dogs/${DOG_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, BASE_DOG);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route("**/api/v1/dogs", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, [BASE_DOG]);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/dogs/${DOG_ID}/attachments`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "POST") {
      await json(route, 201, HEALTH_ATTACHMENT);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/dogs/${DOG_ID}/health-events`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, events);
      return;
    }
    if (route.request().method() === "POST") {
      const input = route.request().postDataJSON() as Record<string, unknown>;
      const created = {
        id: eventId,
        dogId: DOG_ID,
        type: input.type,
        eventDate: input.eventDate,
        notes: input.notes ?? null,
        weightKg: input.weightKg ?? null,
        clinicName: input.clinicName ?? null,
        vetName: input.vetName ?? null,
        visitReason: input.visitReason ?? null,
        recommendations: input.recommendations ?? null,
        costRub: input.costRub ?? null,
        vaccineName: input.vaccineName ?? null,
        nextDueDate: input.nextDueDate ?? null,
        attachment: input.attachmentId ? HEALTH_ATTACHMENT : null,
        createdAt: "2026-12-22T10:10:00Z",
      };
      events.unshift(created);
      await json(route, 201, created);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/dogs/${DOG_ID}/health-events/*`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "DELETE") {
      events.length = 0;
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(/\/api\/v1\/reminders(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, reminders);
      return;
    }
    if (route.request().method() === "POST") {
      reminderRequest = route.request().postDataJSON() as Record<string, unknown>;
      const created = {
        id: reminderId,
        dogId: DOG_ID,
        dogName: BASE_DOG.name,
        title: reminderRequest.title,
        dueAt: "2099-01-31T06:00:00Z",
        timeZone: "Europe/Moscow",
        recurrence: reminderRequest.recurrence,
        category: reminderRequest.category ?? "OTHER",
        details: reminderRequest.details ?? null,
        assigneeUserId: reminderRequest.assigneeUserId ?? null,
        assigneeEmail:
          reminderRequest.assigneeUserId === MEMBER_ID ? "member@example.com" : null,
        status: "ACTIVE",
        createdAt: "2026-12-22T10:20:00Z",
        updatedAt: "2026-12-22T10:20:00Z",
        history: [],
      };
      reminders.push(created);
      await json(route, 201, created);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/reminders/${reminderId}/complete`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const current = reminders[0];
    const completedAt = "2026-12-22T10:25:00Z";
    const nextDueAt = "2099-02-28T06:00:00Z";
    current.history = [
      {
        id: "88888888-8888-4888-8888-888888888888",
        dueAt: current.dueAt,
        completedAt,
        nextDueAt,
      },
    ];
    current.dueAt = nextDueAt;
    current.updatedAt = completedAt;
    await json(route, 200, current);
  });

  await signIn(page);
  await openOwnerDog(page);

  // Health journal: create an event with a private attachment.
  await page.getByRole("link", { name: "Здоровье" }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/health$`));
  await expect(page.getByRole("heading", { name: "Здоровье" })).toBeVisible();
  await expect(page.getByText("Журнал пока пуст")).toBeVisible();

  await page.getByLabel("Тип события").selectOption("VACCINATION");
  await page.getByLabel("Дата события").fill(todayLocalIso());
  await page.getByLabel("Вакцина").fill("Нобивак DHPPi");
  await page.getByLabel("Следующая прививка").fill("2099-12-20");
  await page.getByLabel("Заметка").fill("Плановая прививка");
  await page.getByLabel("Вложение").setInputFiles({
    name: "vaccine.pdf",
    mimeType: "application/pdf",
    buffer: Buffer.from("%PDF-1.4 mocked test document"),
  });
  await page.getByRole("button", { name: "Добавить в журнал" }).click();

  await expect(page.getByText("Запись добавлена в журнал")).toBeVisible();
  const healthCard = page.locator("article.journal-card").filter({ hasText: "Плановая прививка" });
  await expect(healthCard).toBeVisible();
  await expect(healthCard.getByText("Вакцинация")).toBeVisible();
  await expect(healthCard.getByText("Плановая прививка")).toBeVisible();
  await expect(healthCard.getByText("Вакцина: Нобивак DHPPi")).toBeVisible();
  await expect(healthCard.getByText(/Следующая прививка:/)).toBeVisible();
  await expect(page.getByRole("heading", { name: "Календарь вакцинаций" })).toBeVisible();
  await expect(page.getByText(/Нобивак DHPPi —/)).toBeVisible();
  const attachmentLink = healthCard.getByRole("link", { name: /Открыть вложение/ });
  await expect(attachmentLink).toHaveAttribute("href", HEALTH_ATTACHMENT.downloadUrl);
  await expect(attachmentLink).toContainText("PDF");

  // Journal delete flow.
  await healthCard.getByRole("button", { name: "Удалить", exact: true }).click();
  await healthCard.getByRole("button", { name: "Да, удалить запись" }).click();
  await expect(page.getByText("Запись удалена")).toBeVisible();
  await expect(page.getByText("Журнал пока пуст")).toBeVisible();

  // Reminders: create recurring reminder, complete it, see history and next date.
  await page.getByRole("link", { name: "Напоминания", exact: true }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/reminders$`));
  await expect(page.getByRole("heading", { name: "Напоминания" })).toBeVisible();
  await expect(page.getByText("Напоминаний пока нет")).toBeVisible();

  await page.getByLabel("Название").fill("Обработка от клещей");
  await page.getByLabel("Дата и время").fill("2099-01-31T09:00");
  await page.getByLabel("Повторяемость").selectOption("MONTHLY");
  await page.getByLabel("Категория заботы").selectOption("MEDICATION");
  await page.getByLabel("Детали (необязательно)").fill("1 таблетка после еды");
  await page.getByLabel("Ответственный (необязательно)").selectOption(MEMBER_ID);
  await page.getByRole("button", { name: "Создать напоминание" }).click();

  await expect(page.getByText("Напоминание создано")).toBeVisible();
  expect(reminderRequest).toMatchObject({
    dogId: DOG_ID,
    title: "Обработка от клещей",
    dueLocal: "2099-01-31T09:00",
    recurrence: "MONTHLY",
    category: "MEDICATION",
    details: "1 таблетка после еды",
    assigneeUserId: MEMBER_ID,
  });

  const reminderCard = page.locator("article.journal-card").filter({
    hasText: "Обработка от клещей",
  });
  await expect(reminderCard).toBeVisible();
  await expect(reminderCard).toContainText("Лекарство");
  await expect(reminderCard).toContainText("1 таблетка после еды");
  await expect(reminderCard).toContainText("Ответственный: member@example.com");
  const dueLabel = reminderCard.locator(".journal-card__due");
  await expect(dueLabel).toContainText("31 января 2099");
  await expect(dueLabel).toContainText("09:00");
  await expect(reminderCard.getByText("Каждый месяц · Europe/Moscow")).toBeVisible();

  await reminderCard.getByRole("button", { name: "Отметить выполнение" }).click();
  await expect(
    page.getByText("Выполнение отмечено, следующее срабатывание перенесено"),
  ).toBeVisible();
  await expect(dueLabel).toContainText("28 февраля 2099");
  await expect(reminderCard.getByText("История выполнений (1)")).toBeVisible();
  await reminderCard.getByText("История выполнений (1)").click();
  await expect(reminderCard.getByText(/Срок:/)).toBeVisible();
  await expect(reminderCard.getByText(/Выполнено:/)).toBeVisible();

  // Home shows nearest active reminders and links back to the pet's schedule.
  // Use keyboard activation so the Next.js dev-tools badge cannot cover the
  // bottom-left navigation item in mobile development mode.
  const homeLink = page.getByRole("link", { name: "Главная" });
  await homeLink.focus();
  await page.keyboard.press("Enter");
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByRole("heading", { name: "Ближайшие напоминания" })).toBeVisible();
  const homeCard = page.getByRole("link", { name: /Обработка от клещей/ });
  await expect(homeCard).toBeVisible();
  await expect(homeCard).toContainText(BASE_DOG.name);
  await expect(homeCard).toContainText("Каждый месяц");
  await homeCard.click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/reminders$`));
  await expect(page.locator(".journal-card__due")).toContainText("28 февраля 2099");

  // Shared care calendar aggregates reminders across dogs and can complete them.
  await page.getByRole("link", { name: "Общий календарь заботы" }).click();
  await expect(page).toHaveURL(/\/care$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Календарь заботы");
  const careCard = page.locator("article.journal-card").filter({ hasText: "Обработка от клещей" });
  await expect(careCard).toBeVisible();
  await expect(careCard).toContainText("Лекарство");
  await expect(careCard).toContainText("Ответственный: member@example.com");
  await careCard.getByRole("button", { name: "Отметить выполнение" }).click();
  await expect(page.getByText("Выполнение отмечено, следующее срабатывание перенесено.")).toBeVisible();
  await page.getByLabel("Категория").selectOption("GROOMING");
  await expect(page.getByText("В этой категории задач нет")).toBeVisible();

  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
});

test("owner uploads dog photo, opens public card, and keeps private fields hidden", async ({
  page,
}) => {
  const dog = {
    ...BASE_DOG,
    photo: null as typeof PHOTO | null,
    publicProfile: false,
  };
  let photoFailOnce = true;

  await mockLogin(page);

  await page.route("**/api/v1/dogs", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, [dog]);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/dogs/${DOG_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, dog);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/dogs/${DOG_ID}/photo`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "PUT") {
      if (photoFailOnce) {
        photoFailOnce = false;
        await json(route, 422, { code: "file_infected", message: "File failed the security scan" });
        return;
      }
      dog.photo = PHOTO;
      dog.updatedAt = "2026-12-22T10:00:00Z";
      await json(route, 200, dog);
      return;
    }
    if (route.request().method() === "DELETE") {
      dog.photo = null;
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/dogs/${DOG_ID}/visibility`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "PATCH") {
      const input = route.request().postDataJSON() as { publicProfile: boolean };
      dog.publicProfile = input.publicProfile;
      dog.updatedAt = "2026-12-22T10:01:00Z";
      await json(route, 200, dog);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await page.route(`**/api/v1/public/dogs/${DOG_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    if (!dog.publicProfile) {
      await json(route, 404, { code: "dog_not_found", message: "Dog profile not found" });
      return;
    }
    await json(route, 200, {
      id: dog.id,
      name: dog.name,
      breed: dog.breed,
      sex: dog.sex,
      ageMonths: 45,
      photo: dog.photo,
    });
  });

  await signIn(page);
  await openOwnerDog(page);

  const photoCard = page.locator(".photo-card");
  await expect(photoCard.getByRole("img", { name: "Нет фото питомца Рекс" })).toBeVisible();
  await expect(page.getByText("Скрыта", { exact: true })).toBeVisible();
  await expect(
    page.getByRole("link", { name: "Открыть публичную карточку" }),
  ).toHaveCount(0);

  // The submit button stays disabled until a file is selected.
  await expect(page.getByRole("button", { name: "Загрузить фото" })).toBeDisabled();
  await page.getByLabel("Выбрать фото").setInputFiles({
    name: "avatar.png",
    mimeType: "image/png",
    buffer: Buffer.from([
      0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d,
      0x49, 0x48, 0x44, 0x52, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
    ]),
  });
  await page.getByRole("button", { name: "Загрузить фото" }).click();

  // The server-side antivirus verdict is surfaced with a safe, generic message; retry succeeds.
  await expect(
    page.getByText("Файл не прошёл проверку безопасности. Загрузите другой файл."),
  ).toBeVisible();
  await expect(photoCard.getByRole("img", { name: "Нет фото питомца Рекс" })).toBeVisible();
  await page.getByRole("button", { name: "Загрузить фото" }).click();
  await expect(page.getByText("Фото профиля обновлено")).toBeVisible();
  const uploadedPhoto = photoCard.getByRole("img", { name: "Фото питомца Рекс" });
  await expect(uploadedPhoto).toBeVisible();
  await expect(uploadedPhoto).toHaveAttribute("src", PHOTO.downloadUrl);
  await expect(page.getByRole("button", { name: "Заменить фото" })).toBeVisible();

  // Public profile is opt-in.
  await page.getByRole("button", { name: "Показывать другим" }).click();
  await expect(
    page.getByText("Публичная карточка открыта для других пользователей"),
  ).toBeVisible();
  await expect(page.getByText("Открыта", { exact: true })).toBeVisible();
  const publicLink = page.getByRole("link", { name: "Открыть публичную карточку" });
  await expect(publicLink).toBeVisible();
  await publicLink.click();

  await expect(page).toHaveURL(new RegExp(`/dogs/${DOG_ID}$`));
  await expect(page.getByRole("heading", { level: 1, name: "Рекс" })).toBeVisible();
  const publicPhoto = page.getByRole("img", { name: "Фото питомца Рекс" });
  await expect(publicPhoto).toBeVisible();
  await expect(publicPhoto).toHaveAttribute("src", PHOTO.downloadUrl);
  await expect(page.locator(".public-dog-card__meta")).toContainText("Метис");
  await expect(page.locator(".public-dog-card__meta")).toContainText("Мальчик");
  await expect(page.locator(".public-dog-card__meta")).toContainText("3 года 9 мес.");
  await expect(page.getByText(/Документы, заметки и контакты остаются приватными/)).toBeVisible();
  await expect(page.getByText("Любит мяч")).toHaveCount(0);

  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
});
