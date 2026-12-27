import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for the P1-3 notification settings UI.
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
  id: "notifications-user-1",
  email: "notifications@example.com",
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

type Preferences = {
  reminders: { email: boolean; push: boolean };
  lostPets: { email: boolean; push: boolean };
  moderation: { email: boolean; push: boolean };
  community: { email: boolean; push: boolean };
};

type Settings = Preferences & {
  push: { configured: boolean; vapidPublicKey: string | null; subscriptions: number };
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
      token: "notifications-e2e-token",
      tokenType: "Bearer",
      expiresAt: "2026-12-31T00:00:00Z",
      profile: PROFILE,
    });
  });
  await page.route("**/api/v1/me", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, PROFILE);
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

async function openNotificationsFromProfile(page: Page): Promise<void> {
  await page.getByRole("link", { name: "Настроить уведомления" }).click();
  await expect(page).toHaveURL(/\/notifications$/);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Уведомления");
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

function defaultPreferences(): Preferences {
  return {
    reminders: { email: true, push: true },
    lostPets: { email: true, push: true },
    moderation: { email: true, push: true },
    community: { email: false, push: false },
  };
}

test("user edits topic preferences, resets changes and sees validation/save errors", async ({
  page,
}) => {
  let settings: Settings = {
    ...defaultPreferences(),
    push: { configured: false, vapidPublicKey: null, subscriptions: 0 },
  };
  const savedBodies: Preferences[] = [];
  let failNextSave = false;

  await mockLogin(page);
  await page.route(/\/api\/v1\/notifications\/settings$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    await json(route, 200, settings);
  });
  await page.route("**/api/v1/notifications/preferences", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "PATCH") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    const body = route.request().postDataJSON() as Preferences;
    if (failNextSave) {
      failNextSave = false;
      await json(route, 500, { code: "internal_error", message: "Request could not be completed" });
      return;
    }
    savedBodies.push(body);
    settings = { ...settings, ...body };
    await json(route, 200, settings);
  });

  await page.goto("/notifications");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Уведомления");
  await expect(page.getByText("Войдите в аккаунт")).toBeVisible();

  await signIn(page);
  await expect(page.getByRole("link", { name: "Настроить уведомления" })).toBeVisible();
  await openNotificationsFromProfile(page);

  await expect(page.getByText(/Push-уведомления пока не настроены на сервере/)).toBeVisible();
  const disabledPushButton = page.getByRole("button", {
    name: "Подключить push на этом устройстве",
  });
  await expect(disabledPushButton).toBeDisabled();

  const remindersPush = page.getByRole("checkbox", { name: "Push: Напоминания" });
  const remindersEmail = page.getByRole("checkbox", { name: "Email: Напоминания" });
  const communityEmail = page.getByRole("checkbox", { name: "Email: Жизнь сообщества" });
  const communityPush = page.getByRole("checkbox", { name: "Push: Жизнь сообщества" });
  const saveButton = page.getByRole("button", { name: "Сохранить настройки" });
  const resetButton = page.getByRole("button", { name: "Сбросить изменения" });

  await expect(remindersEmail).toBeChecked();
  await expect(remindersPush).toBeChecked();
  await expect(communityEmail).not.toBeChecked();
  await expect(communityPush).not.toBeChecked();
  await expect(saveButton).toBeDisabled();
  await expect(resetButton).toBeDisabled();

  await remindersPush.uncheck();
  await communityEmail.check();
  await communityPush.check();
  await expect(saveButton).toBeEnabled();
  await saveButton.click();

  await expect(page.getByText("Настройки уведомлений сохранены.")).toBeVisible();
  await expect(saveButton).toBeDisabled();
  expect(savedBodies).toEqual([
    {
      reminders: { email: true, push: false },
      lostPets: { email: true, push: true },
      moderation: { email: true, push: true },
      community: { email: true, push: true },
    },
  ]);

  // Unsaved edit can be reverted back to the saved state.
  await page.getByRole("checkbox", { name: "Email: Потеряшки" }).uncheck();
  await expect(saveButton).toBeEnabled();
  await resetButton.click();
  await expect(page.getByRole("checkbox", { name: "Email: Потеряшки" })).toBeChecked();
  await expect(saveButton).toBeDisabled();

  // Server failure keeps the draft and shows an error; retry succeeds.
  failNextSave = true;
  await page.getByRole("checkbox", { name: "Email: Модерация" }).uncheck();
  await saveButton.click();
  await expect(page.locator(".notifications-form .form-error")).toContainText(
    "Не удалось выполнить запрос",
  );
  await expect(page.getByRole("checkbox", { name: "Email: Модерация" })).not.toBeChecked();
  await expect(saveButton).toBeEnabled();
  await saveButton.click();
  await expect(page.getByText("Настройки уведомлений сохранены.")).toBeVisible();
  expect(savedBodies).toHaveLength(2);
  expect(savedBodies[1].moderation.email).toBe(false);

  await expectNoHorizontalOverflow(page);
});

test("user connects, disconnects and removes all Web Push subscriptions on the device", async ({
  page,
}) => {
  await page.addInitScript(() => {
    let subscribed = false;
    let unsubscribeCalls = 0;
    const fakeSubscription = {
      endpoint: "https://fcm.googleapis.com/fcm/send/playwright-device",
      toJSON() {
        return {
          endpoint: this.endpoint,
          keys: {
            p256dh: "cGxheXdyaWdodC1wMjU2ZGg",
            auth: "cGxheXdyaWdodC1hdXRo",
          },
        };
      },
      async unsubscribe() {
        subscribed = false;
        unsubscribeCalls += 1;
        return true;
      },
    };
    const fakeRegistration = {
      pushManager: {
        async getSubscription() {
          return subscribed ? fakeSubscription : null;
        },
        async subscribe() {
          subscribed = true;
          return fakeSubscription;
        },
      },
    };
    Object.defineProperty(navigator, "serviceWorker", {
      configurable: true,
      value: {
        async getRegistration() {
          return fakeRegistration;
        },
        async register() {
          return fakeRegistration;
        },
        ready: Promise.resolve(fakeRegistration),
      },
    });
    if (!("PushManager" in window)) {
      Object.defineProperty(window, "PushManager", {
        configurable: true,
        value: function PushManager() {},
      });
    }
    let permission = "default";
    const notificationMock = function Notification() {};
    Object.defineProperty(notificationMock, "permission", {
      get() {
        return permission;
      },
    });
    notificationMock.requestPermission = async () => {
      permission = "granted";
      return permission;
    };
    Object.defineProperty(window, "Notification", {
      configurable: true,
      writable: true,
      value: notificationMock,
    });
    Object.defineProperty(window, "__pushTest", {
      configurable: true,
      value: {
        get subscribed() {
          return subscribed;
        },
        get permission() {
          return permission;
        },
        get unsubscribeCalls() {
          return unsubscribeCalls;
        },
      },
    });
  });

  let settings: Settings = {
    ...defaultPreferences(),
    push: { configured: true, vapidPublicKey: "AQID", subscriptions: 0 },
  };
  const subscribeBodies: Array<Record<string, string>> = [];
  const unsubscribeBodies: Array<{ endpoint?: string }> = [];

  await mockLogin(page);
  await page.route(/\/api\/v1\/notifications\/settings$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, settings);
  });
  await page.route("**/api/v1/notifications/push/subscriptions", async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() === "POST") {
      const body = route.request().postDataJSON() as Record<string, string>;
      subscribeBodies.push(body);
      settings = {
        ...settings,
        push: { ...settings.push, subscriptions: Math.min(10, settings.push.subscriptions + 1) },
      };
      await json(route, 201, {
        id: "push-sub-1",
        createdAt: "2026-12-24T10:00:00Z",
        updatedAt: "2026-12-24T10:00:00Z",
      });
      return;
    }
    if (route.request().method() === "DELETE") {
      const body = route.request().postDataJSON() as { endpoint?: string };
      unsubscribeBodies.push(body);
      settings = { ...settings, push: { ...settings.push, subscriptions: 0 } };
      await route.fulfill({ status: 204, headers: CORS_HEADERS });
      return;
    }
    await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
  });

  await signIn(page);
  await openNotificationsFromProfile(page);
  await expect(page.getByText("Сейчас сохранено push-подписок: 0.")).toBeVisible();

  const enableButton = page.getByRole("button", { name: "Подключить push на этом устройстве" });
  await expect(enableButton).toBeEnabled();
  await enableButton.click();
  await expect(page.getByText("Push-уведомления подключены на этом устройстве.")).toBeVisible();
  await expect(page.getByText("Сейчас сохранено push-подписок: 1.")).toBeVisible();
  await expect(page.getByRole("button", { name: "Отключить push на этом устройстве" })).toBeVisible();
  expect(subscribeBodies).toEqual([
    {
      endpoint: "https://fcm.googleapis.com/fcm/send/playwright-device",
      p256dh: "cGxheXdyaWdodC1wMjU2ZGg",
      auth: "cGxheXdyaWdodC1hdXRo",
    },
  ]);
  expect(await page.evaluate(() => (window as unknown as { __pushTest: { subscribed: boolean; permission: string } }).__pushTest.subscribed)).toBe(true);
  expect(await page.evaluate(() => (window as unknown as { __pushTest: { permission: string } }).__pushTest.permission)).toBe("granted");

  // Disconnect this device: server deletes by endpoint and browser unsubscribes.
  await page.getByRole("button", { name: "Отключить push на этом устройстве" }).click();
  await expect(page.getByText("Push-уведомления отключены на этом устройстве.")).toBeVisible();
  await expect(page.getByText("Сейчас сохранено push-подписок: 0.")).toBeVisible();
  await expect(enableButton).toBeVisible();
  expect(unsubscribeBodies).toEqual([
    { endpoint: "https://fcm.googleapis.com/fcm/send/playwright-device" },
  ]);
  expect(await page.evaluate(() => (window as unknown as { __pushTest: { subscribed: boolean; unsubscribeCalls: number } }).__pushTest.subscribed)).toBe(false);
  expect(await page.evaluate(() => (window as unknown as { __pushTest: { unsubscribeCalls: number } }).__pushTest.unsubscribeCalls)).toBe(1);

  // Reconnect, then remove all subscriptions with explicit confirmation.
  await enableButton.click();
  await expect(page.getByText("Сейчас сохранено push-подписок: 1.")).toBeVisible();
  await page.getByRole("button", { name: "Удалить все push-подписки (1)" }).click();
  await page.getByRole("button", { name: "Да, удалить все push-подписки" }).click();
  await expect(page.getByText("Все push-подписки удалены.")).toBeVisible();
  await expect(page.getByText("Сейчас сохранено push-подписок: 0.")).toBeVisible();
  expect(unsubscribeBodies).toHaveLength(2);
  expect(unsubscribeBodies[1]).toEqual({});
  expect(await page.evaluate(() => (window as unknown as { __pushTest: { subscribed: boolean } }).__pushTest.subscribed)).toBe(false);

  await expectNoHorizontalOverflow(page);
});
