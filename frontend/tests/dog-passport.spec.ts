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
  email: "passport-owner-e2e@example.com",
  city: CITY,
  locale: "ru",
  onboardingCompleted: true,
  role: "USER",
  phone: "+79130000000",
};

const DOG_ID = "33333333-3333-4333-8333-333333333333";

const BASE_DOG = {
  id: DOG_ID,
  name: "Рекс",
  breed: "Метис",
  birthDate: "2023-04-01",
  sex: "MALE",
  notes: "Любит мяч",
  coatColor: null as string | null,
  distinctiveFeatures: null as string | null,
  microchip: null as string | null,
  publicContact: null as string | null,
  showBreed: true,
  showSex: true,
  showAge: true,
  showPhoto: true,
  showColor: false,
  showFeatures: false,
  showContact: false,
  publicProfile: true,
  photo: null,
  createdAt: "2026-12-21T10:00:00Z",
  updatedAt: "2026-12-21T10:00:00Z",
  accessRole: "OWNER",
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

async function mockLogin(page: Page): Promise<void> {
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "passport-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-30T00:00:00Z",
      profile: OWNER_PROFILE,
    });
  });
}

test("owner edits passport fields, public visibility toggles and opens printable passport", async ({
  page,
}) => {
  let dog = { ...BASE_DOG };
  const patchBodies: Array<Record<string, unknown>> = [];

  await mockLogin(page);
  await page.route("**/api/v1/dogs", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, [dog]);
  });
  await page.route(`**/api/v1/dogs/${DOG_ID}`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "GET") {
      await json(route, 200, dog);
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  await page.route(`**/api/v1/dogs/${DOG_ID}/passport`, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "PATCH") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as Record<string, unknown>;
    patchBodies.push(body);
    dog = {
      ...dog,
      coatColor: (body.coatColor as string | null) ?? null,
      distinctiveFeatures: (body.distinctiveFeatures as string | null) ?? null,
      microchip: (body.microchip as string | null) ?? null,
      publicContact: (body.publicContact as string | null) ?? null,
      showBreed: Boolean(body.showBreed),
      showSex: Boolean(body.showSex),
      showAge: Boolean(body.showAge),
      showPhoto: Boolean(body.showPhoto),
      showColor: Boolean(body.showColor),
      showFeatures: Boolean(body.showFeatures),
      showContact: Boolean(body.showContact),
    };
    await json(route, 200, dog);
  });
  await page.route(`**/api/v1/dogs/${DOG_ID}/health-events`, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [
      {
        id: "event-vaccine",
        dogId: DOG_ID,
        type: "VACCINATION",
        eventDate: "2026-11-20",
        notes: "Перенёс хорошо",
        weightKg: null,
        clinicName: null,
        vetName: null,
        visitReason: null,
        recommendations: null,
        costRub: null,
        vaccineName: "Нобивак DHPPi",
        nextDueDate: "2027-11-20",
        attachment: null,
        createdAt: "2026-11-20T10:00:00Z",
      },
    ]);
  });
  await page.route(`**/api/v1/dogs/${DOG_ID}/medical-alerts`, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [
      {
        id: "alert-1",
        dogId: DOG_ID,
        kind: "ALLERGY",
        title: "Курица",
        details: "Отёк морды",
        severity: "SEVERE",
        createdAt: "2026-11-01T10:00:00Z",
      },
    ]);
  });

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
  await page.getByRole("link", { name: "Собака" }).click();
  await expect(page).toHaveURL(/\/dog$/);
  await page.getByRole("link", { name: "Открыть" }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}$`));
  await page.getByRole("link", { name: "Открыть паспорт" }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/passport$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Паспорт питомца");

  // Validation: showing a contact without a value is blocked in the client.
  await page.getByLabel("Показывать контакт для связи").check();
  await page.getByRole("button", { name: "Сохранить паспорт и настройки" }).click();
  await expect(
    page.getByText("Чтобы показать контакт в публичной карточке, укажите его"),
  ).toBeVisible();
  expect(patchBodies).toHaveLength(0);

  await page.getByLabel("Окрас и шерсть").fill("рыжий с белым");
  await page.getByLabel("Микрочип").fill("643000000000001");
  await page.getByLabel("Особые приметы", { exact: true }).fill("белое пятно на груди");
  await page.getByLabel("Контакт для публичной карточки").fill("@rex_owner");
  await page.getByLabel("Показывать породу").uncheck();
  await page.getByLabel("Показывать пол").uncheck();
  await page.getByLabel("Показывать окрас").check();
  await page.getByLabel("Показывать особые приметы").check();
  await page.getByRole("button", { name: "Сохранить паспорт и настройки" }).click();
  await expect(page.getByText("Паспорт и настройки публичной карточки сохранены.")).toBeVisible();
  expect(patchBodies).toHaveLength(1);
  expect(patchBodies[0]).toMatchObject({
    coatColor: "рыжий с белым",
    microchip: "643000000000001",
    distinctiveFeatures: "белое пятно на груди",
    publicContact: "@rex_owner",
    showBreed: false,
    showSex: false,
    showColor: true,
    showFeatures: true,
    showContact: true,
  });

  // Printable passport shows private fields and the owner's contact.
  await page.getByRole("link", { name: "Открыть печатный паспорт" }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/passport/print$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Паспорт питомца");
  await expect(page.getByText(/Окрас и шерсть: рыжий с белым/)).toBeVisible();
  await expect(page.getByText(/Микрочип: 643000000000001/)).toBeVisible();
  await expect(page.getByText(/Контакты владельца: passport-owner-e2e@example\.com/)).toBeVisible();
  await expect(page.getByText("Курица")).toBeVisible();
  await expect(page.getByText("Нобивак DHPPi")).toBeVisible();
  await expect(page.getByRole("button", { name: "Печать / сохранить PDF" })).toBeVisible();

  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth,
  );
  expect(overflow).toBe(false);
});
