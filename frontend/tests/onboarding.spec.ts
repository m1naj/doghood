import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for onboarding and city-change checks.
// These city records exist only inside this test, not in the repository seed.
const MOSCOW = {
  id: "11111111-1111-4111-8111-111111111111",
  name: "Москва",
  region: "Москва",
  countryCode: "RU",
  timeZone: "Europe/Moscow",
  demo: false,
  centerLat: 55.751244,
  centerLon: 37.618423,
};
const SPB = {
  id: "city-mock-spb",
  name: "Санкт-Петербург",
  region: "Санкт-Петербург",
  countryCode: "RU",
  timeZone: "Europe/Moscow",
  demo: false,
  centerLat: 59.9391313,
  centerLon: 30.3159004,
};
const NOVOSIBIRSK = {
  id: "city-mock-nsk",
  name: "Новосибирск",
  region: "Новосибирская обл.",
  countryCode: "RU",
  timeZone: "Asia/Novosibirsk",
  demo: false,
  centerLat: 55.028191,
  centerLon: 82.9211489,
};
const KRASNOYARSK = {
  id: "city-mock-kras",
  name: "Красноярск",
  region: "Красноярский край",
  countryCode: "RU",
  timeZone: "Asia/Krasnoyarsk",
  demo: false,
  centerLat: 56.0093879,
  centerLon: 92.8524806,
};
const VLADIVOSTOK = {
  id: "city-mock-vvo",
  name: "Владивосток",
  region: "Приморский край",
  countryCode: "RU",
  timeZone: "Asia/Vladivostok",
  demo: false,
  centerLat: 43.115542,
  centerLon: 131.885494,
};
const FEATURED = [MOSCOW, SPB, NOVOSIBIRSK, KRASNOYARSK];

const PROFILE_BEFORE = {
  id: "22222222-2222-4222-8222-222222222222",
  email: "e2e@example.com",
  city: null,
  locale: "ru",
  onboardingCompleted: false,
  role: "USER",
  emailVerified: false,
};

const PROFILE_AFTER = {
  ...PROFILE_BEFORE,
  city: MOSCOW,
  onboardingCompleted: true,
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

function searchCities(query: string) {
  const normalized = query.trim().toLowerCase();
  if (!normalized) return FEATURED;
  const all = [...FEATURED, VLADIVOSTOK];
  return all.filter(
    (city) =>
      city.name.toLowerCase().includes(normalized) ||
      city.region.toLowerCase().includes(normalized),
  );
}

async function mockCities(page: Page, options?: { failFirst?: boolean }): Promise<void> {
  let failNext = Boolean(options?.failFirst);
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    if (failNext) {
      failNext = false;
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    const url = new URL(route.request().url());
    const query = url.searchParams.get("q") ?? "";
    const limit = Number(url.searchParams.get("limit") ?? "20");
    await json(route, 200, searchCities(query).slice(0, limit));
  });
}

test("registration, city search, selected-city validation and onboarding reach a real profile state", async ({
  page,
}) => {
  const onboardingBodies: unknown[] = [];
  const verifiedTokens: unknown[] = [];

  await page.route("**/api/v1/auth/register", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 201, {
      email: "e2e@example.com",
      verificationSent: true,
    });
  });
  await page.route("**/api/v1/auth/verify-email", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as { token: string };
    verifiedTokens.push(body);
    await json(route, 200, {
      token: "e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile: { ...PROFILE_BEFORE, emailVerified: true },
    });
  });
  await mockCities(page);
  await page.route("**/api/v1/me/onboarding", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "PATCH") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as { cityId: string; locale: string };
    onboardingBodies.push(body);
    await json(route, 200, {
      ...PROFILE_BEFORE,
      city: body.cityId === VLADIVOSTOK.id ? VLADIVOSTOK : MOSCOW,
      onboardingCompleted: true,
    });
  });

  await page.goto("/register");
  await page.getByLabel("Email").fill("e2e@example.com");
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Создать аккаунт" }).click();

  // Registration does not sign the user in until the email link is opened.
  await expect(page).toHaveURL(/\/verify-email\?email=e2e%40example\.com&sent=1$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подтверждение email");
  await expect(page.getByText(/Мы отправили письмо для подтверждения на/)).toBeVisible();
  await expect(page.getByRole("button", { name: "Отправить письмо ещё раз" })).toBeVisible();

  // Opening the emailed link confirms the email and signs the user in.
  await page.goto("/verify-email?token=verify-token");
  await expect(page).toHaveURL(/\/onboarding$/);
  expect(verifiedTokens).toEqual([{ token: "verify-token" }]);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Настройка профиля");
  await expect(page.getByText("Города", { exact: true })).toBeVisible();
  for (const city of FEATURED) {
    await expect(page.getByRole("button", { name: new RegExp(city.name) })).toBeVisible();
  }
  await expect(page.getByText("Город пока не выбран.")).toBeVisible();

  // Submitting without a city is blocked on the client with an explanation.
  await page.getByRole("button", { name: "Продолжить" }).click();
  await expect(page.getByText("Выберите город, чтобы продолжить.")).toBeVisible();
  expect(onboardingBodies).toHaveLength(0);

  // Search covers all cities of Russia, not only the featured four.
  await page.getByLabel("Поиск города").fill("Влад");
  await expect(page.getByText("Результаты поиска")).toBeVisible();
  await page.getByRole("button", { name: /Владивосток/ }).click();
  await expect(page.getByText("Выбран город: Владивосток (Приморский край).")).toBeVisible();
  await page.getByRole("button", { name: "Продолжить" }).click();

  await expect(page).toHaveURL(/\/profile$/);
  expect(onboardingBodies).toEqual([{ cityId: VLADIVOSTOK.id, locale: "ru" }]);
  await expect(page.getByText("e2e@example.com")).toBeVisible();
  await expect(page.getByText("Владивосток · Приморский край")).toBeVisible();
  await expect(page.getByText("демо", { exact: true })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Сменить город" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Открыть очередь модерации" })).toHaveCount(0);
});

test("owner changes city later from profile with error, retry, empty and success states", async ({
  page,
}) => {
  const cityBodies: unknown[] = [];
  let currentCity = MOSCOW;
  let failNextChange = false;

  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, {
      token: "e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile: { ...PROFILE_AFTER, city: currentCity },
    });
  });
  await mockCities(page, { failFirst: true });
  await page.route("**/api/v1/me/city", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "PATCH") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as { cityId: string };
    cityBodies.push(body);
    if (failNextChange) {
      failNextChange = false;
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    currentCity = body.cityId === VLADIVOSTOK.id ? VLADIVOSTOK : NOVOSIBIRSK;
    await json(route, 200, { ...PROFILE_AFTER, city: currentCity });
  });

  await page.goto("/login");
  await page.getByLabel("Email").fill("e2e@example.com");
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
  await expect(page.getByText("Москва", { exact: true })).toBeVisible();

  await page.getByRole("button", { name: "Сменить город" }).click();
  // First city request fails -> error state with retry.
  await expect(
    page.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(page.getByText("Города", { exact: true })).toBeVisible();

  // Unknown city -> helpful empty state, no invented cities.
  await page.getByLabel("Поиск города").fill("Атлантида");
  await expect(page.getByText("Город не найден")).toBeVisible();
  await expect(page.getByText("Проверьте написание или попробуйте другой запрос.")).toBeVisible();

  // Real city search -> select -> save.
  await page.getByLabel("Поиск города").fill("Влад");
  await page.getByRole("button", { name: /Владивосток/ }).click();
  await expect(page.getByText("Выбран город: Владивосток (Приморский край).")).toBeVisible();
  await page.getByRole("button", { name: "Сохранить город" }).click();
  await expect(
    page.getByText("Город изменён: Владивосток. Поиск мест теперь использует его центр."),
  ).toBeVisible();
  expect(cityBodies).toEqual([{ cityId: VLADIVOSTOK.id }]);
  await expect(page.getByText("Владивосток · Приморский край")).toBeVisible();
  await expect(page.getByRole("button", { name: "Сменить город" })).toBeVisible();
  await expect(page.getByText("Москва", { exact: true })).toHaveCount(0);

  // Failed save keeps the previous city and reports the error.
  failNextChange = true;
  await page.getByRole("button", { name: "Сменить город" }).click();
  await expect(page.getByText("Города", { exact: true })).toBeVisible();
  await page.getByLabel("Поиск города").fill("Новосиб");
  await page.getByRole("button", { name: /Новосибирск/ }).click();
  await page.getByRole("button", { name: "Сохранить город" }).click();
  await expect(
    page.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  expect(cityBodies).toHaveLength(2);
  await page.getByRole("button", { name: "Отмена" }).click();
  await expect(page.getByText("Владивосток · Приморский край")).toBeVisible();
  await expectNoHorizontalOverflow(page);
});

test("profile asks for login when there is no session", async ({ page }) => {
  await page.goto("/profile");

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Профиль");
  await expect(page.getByText("Войдите в аккаунт")).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти" })).toBeVisible();
});

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}
