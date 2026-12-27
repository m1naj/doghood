import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for P1-4 lost-pet extension and report photos.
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
  id: "lost-p14-owner",
  email: "lost-p14@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  emailVerified: true,
};

const PHOTO_JPEG = {
  id: "report-photo-jpeg",
  mimeType: "image/jpeg",
  sizeBytes: 128,
  createdAt: "2026-12-24T10:00:00Z",
  downloadUrl: "https://storage.example.test/report-photo-1.jpg?X-Amz-Expires=300",
  downloadUrlExpiresAt: "2026-12-24T10:05:00Z",
};

const PHOTO_PNG = {
  id: "report-photo-png",
  mimeType: "image/png",
  sizeBytes: 96,
  createdAt: "2026-12-24T10:01:00Z",
  downloadUrl: "https://storage.example.test/report-photo-2.png?X-Amz-Expires=300",
  downloadUrlExpiresAt: "2026-12-24T10:06:00Z",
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
      token: "lost-pets-p14-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
      profile: PROFILE,
    });
  });
  await page.route("**/api/v1/me", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, PROFILE);
  });
  await page.route(/\/api\/v1\/community\/posts(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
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

async function openLostPetsFromCommunity(page: Page): Promise<void> {
  const link = page.getByRole("link", { name: /^(Сообщество|Лента)$/ });
  await link.focus();
  await page.keyboard.press("Enter");
  await expect(page).toHaveURL(/\/community$/);
  await page.getByRole("link", { name: "Открыть доску объявлений" }).click();
  await expect(page).toHaveURL(/\/lost-pets$/);
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

function foundReport(
  id: string,
  overrides: Record<string, unknown> = {},
): Record<string, unknown> & { id: string; photo: typeof PHOTO_JPEG | null } {
  return {
    id,
    reportType: "FOUND",
    status: "NEEDS_REVIEW",
    petName: "Найденный пёс",
    description: "Найден рыжий пёс в ошейнике возле детской площадки.",
    approximateArea: "Двор у детской площадки",
    approxLat: 55.75,
    approxLon: 37.62,
    cityId: CITY.id,
    cityName: CITY.name,
    dog: null,
    photo: null,
    createdAt: "2026-12-24T09:00:00Z",
    updatedAt: "2026-12-24T09:00:00Z",
    publishedAt: null,
    expiresAt: null,
    closedAt: null,
    extendedAt: null,
    moderatedAt: null,
    rejectionReason: null,
    rejectionComment: null,
    ...overrides,
  } as Record<string, unknown> & { id: string; photo: typeof PHOTO_JPEG | null };
}

test("owner extends an active report once and uploads, replaces and deletes a pending found-dog photo", async ({
  page,
}) => {
  const active = foundReport("lost-p14-active", {
    status: "ACTIVE",
    petName: "Активное объявление",
    publishedAt: "2026-12-20T10:00:00Z",
    expiresAt: "2027-01-19T10:00:00Z",
    moderatedAt: "2026-12-20T10:00:00Z",
  });
  let pending = foundReport("lost-p14-pending");
  const extendCalls: string[] = [];
  const photoCalls: Array<{ method: string; id: string }> = [];

  await mockLoginAndShell(page);
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, { items: [active], total: 1, limit: 10, offset: 0 });
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [active, pending]);
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/[^/]+\/extend$/, async (route) => {
    if (await preflight(route)) return;
    const id = decodeURIComponent(route.request().url().split("/").at(-2) ?? "");
    if (route.request().method() !== "POST" || id !== active.id) {
      await json(route, 404, { code: "lost_pet_report_not_found", message: "Not found" });
      return;
    }
    extendCalls.push(id);
    const extended = {
      ...active,
      expiresAt: "2027-02-18T10:00:00Z",
      extendedAt: "2026-12-24T10:30:00Z",
      updatedAt: "2026-12-24T10:30:00Z",
    };
    await json(route, 200, extended);
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/[^/]+\/photo$/, async (route) => {
    if (await preflight(route)) return;
    const id = decodeURIComponent(route.request().url().split("/").at(-2) ?? "");
    if (id !== pending.id) {
      await json(route, 404, { code: "lost_pet_report_not_found", message: "Not found" });
      return;
    }
    photoCalls.push({ method: route.request().method(), id });
    if (route.request().method() === "PUT") {
      pending = {
        ...pending,
        photo: pending.photo ? PHOTO_PNG : PHOTO_JPEG,
        updatedAt: "2026-12-24T10:31:00Z",
      };
      await json(route, 200, pending);
      return;
    }
    if (route.request().method() === "DELETE") {
      pending = { ...pending, photo: null, updatedAt: "2026-12-24T10:32:00Z" };
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await signIn(page);
  await openLostPetsFromCommunity(page);
  const mineSection = page.getByRole("region", { name: "Мои объявления" });
  const activeCard = mineSection.locator("article.lost-pet-card").filter({
    hasText: "Активное объявление",
  });
  const pendingCard = mineSection.locator("article.lost-pet-card").filter({
    hasText: "Найденный пёс",
  });

  // One-time +30-day extension.
  const extendButton = activeCard.getByRole("button", { name: "Продлить на 30 дней" });
  await expect(extendButton).toBeVisible();
  await extendButton.click();
  await expect(
    page.getByText(/Объявление продлено на 30 дней — действует до/),
  ).toBeVisible();
  await expect(activeCard.getByRole("button", { name: "Продлить на 30 дней" })).toHaveCount(0);
  await expect(activeCard).toContainText("Продлено");
  expect(extendCalls).toEqual([active.id]);

  // Pending report photo upload -> replace -> delete.
  const photoInput = pendingCard.getByLabel("Фото объявления (необязательно)");
  await expect(photoInput).toBeVisible();
  await photoInput.setInputFiles({
    name: "found.jpg",
    mimeType: "image/jpeg",
    buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]),
  });
  await pendingCard.getByRole("button", { name: "Загрузить фото" }).click();
  await expect(
    page.getByText("Фото объявления загружено. Оно проверено антивирусом и очищено от метаданных."),
  ).toBeVisible();
  await expect(pendingCard.getByAltText("Фото из объявления: Найденный пёс")).toBeVisible();
  await expect(pendingCard.locator(".lost-pet-dog--report-photo")).toContainText(
    "метаданные EXIF/GPS удалены",
  );

  await photoInput.setInputFiles({
    name: "replacement.png",
    mimeType: "image/png",
    buffer: Buffer.from([0x89, 0x50, 0x4e, 0x47]),
  });
  await pendingCard.getByRole("button", { name: "Заменить фото" }).click();
  await expect(
    page.getByText("Фото объявления заменено. Оно проверено антивирусом и очищено от метаданных."),
  ).toBeVisible();
  await expect(pendingCard.getByAltText("Фото из объявления: Найденный пёс")).toHaveAttribute(
    "src",
    PHOTO_PNG.downloadUrl,
  );

  await pendingCard.getByRole("button", { name: "Удалить фото" }).click();
  await expect(page.getByText("Фото объявления удалено.")).toBeVisible();
  await expect(pendingCard.getByAltText("Фото из объявления: Найденный пёс")).toHaveCount(0);
  await expect(pendingCard.getByRole("button", { name: "Загрузить фото" })).toBeVisible();
  expect(photoCalls).toEqual([
    { method: "PUT", id: pending.id },
    { method: "PUT", id: pending.id },
    { method: "DELETE", id: pending.id },
  ]);

  // A report linked to a dog profile does not offer a separate report-photo input.
  await expect(activeCard.getByLabel("Фото объявления (необязательно)")).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});

test("creating a FOUND report uploads an optional photo and reports upload failure without losing the report", async ({
  page,
}) => {
  const createBodies: Array<Record<string, unknown>> = [];
  const photoUploads: string[] = [];
  let createdCount = 0;
  let failNextPhoto = false;

  await mockLoginAndShell(page);
  await page.route(/\/api\/v1\/dogs$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, { items: [], total: 0, limit: 10, offset: 0 });
      return;
    }
    if (route.request().method() === "POST") {
      createdCount += 1;
      const body = route.request().postDataJSON() as Record<string, unknown>;
      createBodies.push(body);
      await json(route, 201, foundReport(`lost-p14-created-${createdCount}`, {
        petName: body.petName ?? null,
        description: body.description,
        approximateArea: body.approximateArea,
      }));
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/mine$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, []);
  });
  await page.route(/\/api\/v1\/lost-pet-reports\/[^/]+\/photo$/, async (route) => {
    if (await preflight(route)) return;
    const id = decodeURIComponent(route.request().url().split("/").at(-2) ?? "");
    photoUploads.push(id);
    if (failNextPhoto) {
      failNextPhoto = false;
      await json(route, 422, { code: "file_infected", message: "File is infected" });
      return;
    }
    await json(route, 200, foundReport(id, { photo: PHOTO_JPEG }));
  });

  await signIn(page);
  await openLostPetsFromCommunity(page);
  await page.getByRole("link", { name: "Подать объявление" }).click();
  await expect(page).toHaveURL(/\/lost-pets\/new$/);

  // FOUND reports offer an optional photo; LOST reports with a linked dog hide it (no dogs here).
  await expect(page.getByLabel("Фото (необязательно)")).toBeVisible();
  await page.getByRole("radio", { name: "Найдена собака" }).check();
  await page.getByLabel("Кличка (если известна)").fill("Найденный пёс");
  await page
    .getByLabel("Описание")
    .fill("Найден рыжий пёс в ошейнике возле детской площадки, очень ласковый.");
  await page.getByLabel("Приблизительный район и ориентир").fill("Двор у детской площадки");
  await page.getByLabel("Контакт для связи").fill("+7 913 555-00-01");
  await page.getByLabel("Фото (необязательно)").setInputFiles({
    name: "found-dog.jpg",
    mimeType: "image/jpeg",
    buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]),
  });
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();

  await expect(
    page.getByRole("heading", { name: "Объявление отправлено на модерацию" }),
  ).toBeVisible();
  await expect(
    page.getByText("Фото прикреплено: оно проверено антивирусом, а метаданные EXIF/GPS удалены."),
  ).toBeVisible();
  expect(createBodies).toHaveLength(1);
  expect(createBodies[0]).toMatchObject({
    reportType: "FOUND",
    petName: "Найденный пёс",
    description: "Найден рыжий пёс в ошейнике возле детской площадки, очень ласковый.",
    approximateArea: "Двор у детской площадки",
    contact: "+7 913 555-00-01",
  });
  expect(typeof createBodies[0].eventAt).toBe("string");
  expect(photoUploads).toEqual(["lost-p14-created-1"]);

  // Second attempt: report is created, but infected photo upload fails clearly and report is kept.
  await page.getByRole("button", { name: "Подать ещё одно" }).click();
  await page.getByRole("radio", { name: "Найдена собака" }).check();
  await page
    .getByLabel("Описание")
    .fill("Найден ещё один пёс с голубым ошейником возле магазина.");
  await page.getByLabel("Приблизительный район и ориентир").fill("Магазин на углу");
  await page.getByLabel("Контакт для связи").fill("+7 913 555-00-02");
  failNextPhoto = true;
  await page.getByLabel("Фото (необязательно)").setInputFiles({
    name: "infected.jpg",
    mimeType: "image/jpeg",
    buffer: Buffer.from([0xff, 0xd8, 0xff, 0xd9]),
  });
  await page.getByRole("button", { name: "Отправить на модерацию" }).click();

  await expect(
    page.getByRole("heading", { name: "Объявление отправлено на модерацию" }),
  ).toBeVisible();
  await expect(page.locator(".lost-pet-success .form-error")).toContainText(
    "Объявление создано, но фото не загрузилось",
  );
  await expect(page.locator(".lost-pet-success .form-error")).toContainText(
    "не прошёл проверку безопасности",
  );
  await expect(
    page.getByText("Фото прикреплено: оно проверено антивирусом, а метаданные EXIF/GPS удалены."),
  ).toHaveCount(0);
  expect(createBodies).toHaveLength(2);
  expect(photoUploads).toEqual(["lost-p14-created-1", "lost-p14-created-2"]);
  await expect(page.getByRole("link", { name: "Перейти к объявлениям" })).toBeVisible();
  await expectNoHorizontalOverflow(page);
});
