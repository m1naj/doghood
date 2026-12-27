import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for the email confirmation flow (P0-1).
// No real mail is sent and no test addresses exist in the repository.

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

const VERIFIED_PROFILE = {
  id: "33333333-3333-4333-8333-333333333333",
  email: "verified-e2e@example.com",
  city: null,
  locale: "ru",
  onboardingCompleted: false,
  role: "USER",
  emailVerified: true,
};

const GENERIC_SENT =
  "Если аккаунт с таким email существует и ещё не подтверждён, мы отправили новое письмо. Проверьте входящие и папку «Спам».";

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

test("pending screen after registration resends with disabled, error and generic success states", async ({
  page,
}) => {
  const resendBodies: unknown[] = [];
  let failNext = true;

  await page.route("**/api/v1/auth/resend-verification", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    resendBodies.push(route.request().postDataJSON());
    await new Promise((resolve) => setTimeout(resolve, 150));
    if (failNext) {
      failNext = false;
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 202, { status: "accepted" });
  });

  await page.goto("/verify-email?email=pending-e2e%40example.com&sent=1");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подтверждение email");
  await expect(page.getByText(/Мы отправили письмо для подтверждения на/)).toBeVisible();
  await expect(page.getByText("pending-e2e@example.com")).toBeVisible();
  const resendButton = page.getByRole("button", { name: "Отправить письмо ещё раз" });
  await expect(resendButton).toBeEnabled();

  // First attempt fails: button is disabled while sending, then an error with retry appears.
  await resendButton.click();
  await expect(page.getByRole("button", { name: "Отправляем…" })).toBeDisabled();
  await expect(
    page.getByText("Не удалось выполнить запрос. Попробуйте ещё раз."),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: "Отправить письмо ещё раз" })).toBeEnabled();

  // Second attempt succeeds with the same generic message for any email.
  await page.getByRole("button", { name: "Отправить письмо ещё раз" }).click();
  await expect(page.getByRole("button", { name: "Отправляем…" })).toBeDisabled();
  await expect(page.getByText(GENERIC_SENT)).toBeVisible();
  await expect(page.getByText(/Мы отправили письмо для подтверждения на/)).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Отправить письмо ещё раз" })).toBeEnabled();
  expect(resendBodies).toEqual([
    { email: "pending-e2e@example.com" },
    { email: "pending-e2e@example.com" },
  ]);

  await expect(page.getByRole("link", { name: "Войти" })).toHaveAttribute("href", "/login");
  await expectNoHorizontalOverflow(page);
});

test("verify link shows loading, posts once and signs the user in toward onboarding", async ({
  page,
}) => {
  const verifyBodies: unknown[] = [];

  await page.route("**/api/v1/auth/verify-email", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    verifyBodies.push(route.request().postDataJSON());
    // Keep the loading state visible long enough under a fully parallel run.
    await new Promise((resolve) => setTimeout(resolve, 2000));
    await json(route, 200, {
      token: "verified-session-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile: VERIFIED_PROFILE,
    });
  });

  await page.goto("/verify-email?token=one-time-token-123");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подтверждение email");
  await expect(page.getByText("Подтверждаем email")).toBeVisible();
  await expect(
    page.getByText("Проверяем ссылку из письма. Это займёт пару секунд."),
  ).toBeVisible();

  // Success stores the session and continues to onboarding (not the login-required empty state).
  await expect(page).toHaveURL(/\/onboarding$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Настройка профиля");
  await expect(page.getByText("Город пока не выбран.")).toBeVisible();
  await expect(page.getByText("Нужно войти в аккаунт")).toHaveCount(0);
  expect(verifyBodies).toEqual([{ token: "one-time-token-123" }]);
  await expectNoHorizontalOverflow(page);
});

test("verify link for an owner with finished onboarding goes straight to profile", async ({
  page,
}) => {
  await page.route("**/api/v1/auth/verify-email", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, {
      token: "verified-session-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-23T00:00:00Z",
      profile: {
        ...VERIFIED_PROFILE,
        city: MOSCOW,
        onboardingCompleted: true,
      },
    });
  });

  await page.goto("/verify-email?token=returning-token-456");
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
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Профиль");
  await expect(page.getByText("verified-e2e@example.com")).toBeVisible();
  await expect(page.getByText("Москва", { exact: true })).toBeVisible();
});

test("invalid or expired link shows error and offers a new link through client navigation", async ({
  page,
}) => {
  const verifyBodies: unknown[] = [];
  await page.route("**/api/v1/auth/verify-email", async (route) => {
    if (await preflight(route)) return;
    verifyBodies.push(route.request().postDataJSON());
    await json(route, 400, {
      code: "invalid_verification_token",
      message: "Verification link is invalid or expired",
    });
  });

  await page.goto("/verify-email?token=expired-token");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подтверждение email");
  await expect(
    page.getByRole("heading", { name: "Не удалось подтвердить email" }),
  ).toBeVisible();
  await expect(
    page.getByText(
      "Ссылка подтверждения недействительна или истекла. Запросите новое письмо.",
    ),
  ).toBeVisible();
  const retryLink = page.getByRole("link", { name: "Запросить новое письмо" });
  await expect(retryLink).toBeVisible();
  expect(verifyBodies).toEqual([{ token: "expired-token" }]);

  // The action is a client-side navigation, so state must reset to the resend form.
  await retryLink.click();
  await expect(page).toHaveURL(/\/verify-email$/);
  await expect(
    page.getByText(
      "Введите email, указанный при регистрации, и мы отправим новое письмо для подтверждения.",
    ),
  ).toBeVisible();
  await expect(page.getByLabel("Email", { exact: true })).toBeVisible();
  await expect(page.getByRole("button", { name: "Отправить письмо" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти" })).toHaveAttribute("href", "/login");
  await expectNoHorizontalOverflow(page);
});

test("manual verify page validates email input and shows generic resend feedback", async ({
  page,
}) => {
  const resendBodies: unknown[] = [];
  await page.route("**/api/v1/auth/resend-verification", async (route) => {
    if (await preflight(route)) return;
    resendBodies.push(route.request().postDataJSON());
    await json(route, 202, { status: "accepted" });
  });

  await page.goto("/verify-email");
  await expect(page.getByLabel("Email", { exact: true })).toBeVisible();

  // Blank submit is stopped on the client without any request.
  await page.getByRole("button", { name: "Отправить письмо" }).click();
  await expect(
    page.getByText("Укажите email, на который зарегистрирован аккаунт."),
  ).toBeVisible();
  expect(resendBodies).toEqual([]);

  // Any email receives the same generic 202 message; existence is never revealed.
  await page.getByLabel("Email", { exact: true }).fill("stranger@example.com");
  await page.getByRole("button", { name: "Отправить письмо" }).click();
  await expect(page.getByText(GENERIC_SENT)).toBeVisible();
  await expect(
    page.getByRole("button", { name: "Отправить письмо ещё раз" }),
  ).toBeVisible();
  // The generic success state does not echo the address or confirm that it exists.
  await expect(page.getByText("stranger@example.com")).toHaveCount(0);
  expect(resendBodies).toEqual([{ email: "stranger@example.com" }]);
  await expectNoHorizontalOverflow(page);
});

test("login explains unverified email, links to resend and hides the hint for wrong password", async ({
  page,
}) => {
  let wrongPasswordNext = true;
  await page.route("**/api/v1/auth/login", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "POST") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    if (wrongPasswordNext) {
      wrongPasswordNext = false;
      await json(route, 403, { code: "email_not_verified", message: "Email is not confirmed" });
      return;
    }
    await json(route, 401, { code: "invalid_credentials", message: "Invalid credentials" });
  });

  await page.goto("/login");
  await page.getByLabel("Email", { exact: true }).fill("unverified-e2e@example.com");
  await page.getByLabel("Пароль").fill("Sup3rSecret!");
  await page.getByRole("button", { name: "Войти" }).click();

  await expect(
    page.getByText("Подтвердите email — мы отправили ссылку на вашу почту."),
  ).toBeVisible();
  const resendLink = page.getByRole("link", {
    name: "Отправить письмо для подтверждения ещё раз",
  });
  await expect(resendLink).toHaveAttribute(
    "href",
    "/verify-email?email=unverified-e2e%40example.com",
  );

  await resendLink.click();
  await expect(page).toHaveURL(/\/verify-email\?email=unverified-e2e%40example.com$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Подтверждение email");
  // Coming from login does not claim a letter was already sent.
  await expect(page.getByText(/Подтвердите email/)).toBeVisible();
  await expect(page.getByText("unverified-e2e@example.com")).toBeVisible();
  await expect(page.getByText(/Мы отправили письмо для подтверждения на/)).toHaveCount(0);
  await expect(
    page.getByRole("button", { name: "Отправить письмо ещё раз" }),
  ).toBeVisible();

  // A wrong password shows the generic credentials error and no resend hint.
  await page.goto("/login");
  await page.getByLabel("Email", { exact: true }).fill("unverified-e2e@example.com");
  await page.getByLabel("Пароль").fill("wrong-password");
  await page.getByRole("button", { name: "Войти" }).click();
  await expect(page.getByText("Неверный email или пароль")).toBeVisible();
  await expect(
    page.getByRole("link", { name: "Отправить письмо для подтверждения ещё раз" }),
  ).toHaveCount(0);
});
