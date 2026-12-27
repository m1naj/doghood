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
  email: "gallery-owner-e2e@example.com",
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
      token: "gallery-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-30T00:00:00Z",
      profile: OWNER_PROFILE,
    });
  });
}

function photo(id: string, capturedOn: string, caption: string) {
  return {
    id,
    dogId: DOG_ID,
    attachmentId: `attachment-${id}`,
    caption,
    capturedOn,
    createdAt: "2026-12-27T10:00:00Z",
    mimeType: "image/jpeg",
    sizeBytes: 1024,
    downloadUrl: `https://storage.example.test/${id}.jpg?signature=test`,
    downloadUrlExpiresAt: "2026-12-27T10:15:00Z",
  };
}

async function mockDog(page: Page, accessRole: "OWNER" | "MEMBER", photos: ReturnType<typeof photo>[]) {
  const dog = { ...BASE_DOG, accessRole };
  const postedBodies: string[] = [];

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
  await page.route(new RegExp(`/api/v1/dogs/${DOG_ID}/gallery(/[^/?]+)?$`), async (route) => {
    if (await preflight(route)) return;
    const url = new URL(route.request().url());
    if (route.request().method() === "GET") {
      await json(route, 200, photos);
      return;
    }
    if (route.request().method() === "POST") {
      postedBodies.push(route.request().postData() ?? "");
      const created = photo("photo-summer", "2026-07-01", "Летом");
      photos.unshift(created);
      await json(route, 201, created);
      return;
    }
    if (route.request().method() === "DELETE") {
      const id = decodeURIComponent(url.pathname.split("/").at(-1) ?? "");
      const index = photos.findIndex((item) => item.id === id);
      if (index >= 0) photos.splice(index, 1);
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });
  return { postedBodies };
}

async function openGallery(page: Page): Promise<void> {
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
  await page.getByRole("link", { name: "Галерея", exact: true }).click();
  await expect(page).toHaveURL(new RegExp(`/dog/${DOG_ID}/gallery$`));
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Галерея питомца");
}

test("owner uploads, sorts and deletes gallery photos", async ({ page }) => {
  const photos = [
    photo("photo-spring", "2026-05-05", "Весной"),
    photo("photo-winter", "2026-01-10", "Зимой"),
  ];
  const { postedBodies } = await mockDog(page, "OWNER", photos);
  await openGallery(page);

  const cards = page.locator(".gallery-card");
  await expect(cards).toHaveCount(2);
  await expect(cards.first()).toContainText("Весной");
  await expect(page.locator(".gallery-card img")).toHaveCount(2);
  await expect(page.locator(".gallery-card img").first()).toHaveAttribute(
    "src",
    /storage\.example\.test\/photo-spring\.jpg/,
  );

  // Sorting switches the visible order without extra requests.
  await page.getByLabel("Сортировка").selectOption("old");
  await expect(cards.first()).toContainText("Зимой");
  await page.getByLabel("Сортировка").selectOption("new");
  await expect(cards.first()).toContainText("Весной");

  // Upload sends multipart metadata and prepends the new photo.
  await page.locator("#gallery-file").setInputFiles({
    name: "summer.jpg",
    mimeType: "image/jpeg",
    buffer: Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10]),
  });
  await page.getByLabel("Дата снимка").fill("2026-07-01");
  await page.getByLabel("Подпись (необязательно)").fill("Летом");
  await page.getByRole("button", { name: "Добавить в галерею" }).click();
  await expect(page.getByText("Фото добавлено в галерею.")).toBeVisible();
  await expect(cards).toHaveCount(3);
  await expect(cards.first()).toContainText("Летом");
  await expect(cards.first()).toContainText("1 июля 2026");
  expect(postedBodies).toHaveLength(1);
  expect(postedBodies[0]).toContain("Летом");
  expect(postedBodies[0]).toContain("2026-07-01");

  // Delete removes only the selected card.
  await page
    .locator(".gallery-card")
    .filter({ hasText: "Летом" })
    .getByRole("button", { name: "Удалить" })
    .click();
  await expect(page.getByText("Фото удалено из галереи.")).toBeVisible();
  await expect(cards).toHaveCount(2);
  await expect(page.locator(".gallery-card").filter({ hasText: "Летом" })).toHaveCount(0);

  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > window.innerWidth,
  );
  expect(overflow).toBe(false);
});

test("family member sees gallery read-only without upload or delete controls", async ({ page }) => {
  await mockDog(page, "MEMBER", [photo("photo-spring", "2026-05-05", "Весной")]);
  await openGallery(page);

  await expect(page.locator(".gallery-card")).toHaveCount(1);
  await expect(page.getByText("Весной")).toBeVisible();
  await expect(page.getByRole("heading", { name: "Добавить фото" })).toHaveCount(0);
  await expect(page.locator("#gallery-file")).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Удалить" })).toHaveCount(0);
  await expect(page.getByText(/Галерея доступна только для просмотра/)).toBeVisible();
});
