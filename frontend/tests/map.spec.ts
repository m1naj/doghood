import { expect, test, type Page, type Route } from "@playwright/test";

// Explicit Playwright mocks for the P1 OpenStreetMap + geocoder map flow.
const CITY = {
  id: "city-mock-nsk",
  name: "Новосибирск",
  region: "Новосибирская область",
  countryCode: "RU",
  timeZone: "Asia/Novosibirsk",
  demo: false,
  centerLat: 55.028191,
  centerLon: 82.9211489,
};

const CATEGORIES = [
  { id: "c0000000-0000-4000-8000-000000000001", slug: "park", name: "Парки" },
  { id: "c0000000-0000-4000-8000-000000000002", slug: "cafe", name: "Кафе и рестораны" },
];

const PLACE = {
  id: "place-mock-map-1",
  category: CATEGORIES[0],
  name: "Парк у реки (мок)",
  address: "ул. Речная, 1",
  lat: 55.035,
  lon: 82.925,
  distanceMeters: 420,
  verificationStatus: "MODERATOR_VERIFIED",
  demo: false,
  lastVerifiedAt: "2026-12-20T10:00:00Z",
  attributes: [],
};

const GEO_RESULTS = [
  {
    displayName: "Россия, Новосибирская область, Новосибирск, Красный проспект, 1",
    lat: 55.0302,
    lon: 82.9204,
  },
  {
    displayName: "Россия, Новосибирская область, Новосибирск, Красный проспект, 2",
    lat: 55.031,
    lon: 82.921,
  },
];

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

async function mockBase(page: Page): Promise<void> {
  await page.route(/\/api\/v1\/cities(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, [CITY]);
  });
  await page.route("**/api/v1/places/categories", async (route) => {
    if (await preflight(route)) return;
    await json(route, 200, CATEGORIES);
  });
}

async function selectCity(page: Page): Promise<void> {
  await page.getByRole("button", { name: /Новосибирск/ }).click();
  await expect(
    page.getByText("Выбран город: Новосибирск (Новосибирская область)."),
  ).toBeVisible();
}

async function expectNoHorizontalOverflow(page: Page): Promise<void> {
  const overflow = await page.evaluate(() => {
    const viewportWidth = window.innerWidth;
    return document.documentElement.scrollWidth > viewportWidth;
  });
  expect(overflow).toBe(false);
}

test("guest finds an address via the proxy, chooses a result and sees OSM place markers", async ({
  page,
}) => {
  const geocodeRequests: URL[] = [];
  const nearbyRequests: URL[] = [];
  const geocodeAuthHeaders: Array<string | undefined> = [];

  await mockBase(page);
  await page.route(/\/api\/v1\/geo\/search(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    geocodeRequests.push(new URL(route.request().url()));
    geocodeAuthHeaders.push(route.request().headers()["authorization"]);
    await json(route, 200, { results: GEO_RESULTS });
  });
  await page.route(/\/api\/v1\/places\/nearby(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    nearbyRequests.push(new URL(route.request().url()));
    await json(route, 200, { items: [PLACE], total: 1, limit: 10, offset: 0 });
  });

  await page.goto("/map");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Карта");
  await expect(page.getByRole("heading", { name: "Карта OpenStreetMap" })).toBeVisible();
  await expect(
    page.getByText(/Карта появится после выбора города, поиска по адресу или геолокации/),
  ).toBeVisible();
  await expect(page.getByLabel("Адрес в городе города")).toBeDisabled();

  await selectCity(page);
  const mapRegion = page.getByRole("region", {
    name: "Карта OpenStreetMap: точка поиска и найденные места",
  });
  await expect(mapRegion).toBeVisible();
  await expect(mapRegion).toHaveClass(/leaflet-container/);
  await expect(mapRegion.locator(".leaflet-control-attribution")).toContainText(
    "OpenStreetMap",
  );
  await expect(
    mapRegion.locator(".leaflet-control-attribution").getByRole("link", {
      name: "OpenStreetMap",
    }),
  ).toHaveAttribute("href", "https://www.openstreetmap.org/copyright");
  // Automated tests run with NEXT_PUBLIC_MAP_TILE_URL="" so no public tile requests are made.
  expect(await mapRegion.locator(".leaflet-tile-pane img").count()).toBe(0);
  await expect(page.getByRole("link", { name: "Сообщить об ошибке на карте" })).toHaveAttribute(
    "href",
    "https://www.openstreetmap.org/fixthemap",
  );

  // Only an explicit submit triggers geocoding; there is no autocomplete request.
  const addressInput = page.getByLabel("Адрес в городе Новосибирск");
  await addressInput.fill("Кр");
  await page.getByRole("button", { name: "Найти адрес" }).click();
  await expect(page.getByText("Введите адрес: минимум 3 символа.")).toBeVisible();
  expect(geocodeRequests).toHaveLength(0);

  await addressInput.fill("  Красный проспект 1  ");
  await page.getByRole("button", { name: "Найти адрес" }).click();
  await expect(
    page.getByText("Найдено адресов: 2. Выберите адрес, чтобы искать места рядом."),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: GEO_RESULTS[0].displayName })).toBeVisible();
  await expect(page.getByRole("button", { name: GEO_RESULTS[1].displayName })).toBeVisible();
  expect(geocodeRequests).toHaveLength(1);
  expect(geocodeRequests[0].searchParams.get("q")).toBe("Красный проспект 1");
  expect(geocodeRequests[0].searchParams.get("cityId")).toBe(CITY.id);
  expect(geocodeAuthHeaders[0]).toBeUndefined();

  await page.getByRole("button", { name: GEO_RESULTS[0].displayName }).click();
  await expect(page.locator(".place-results__summary")).toHaveText(
    "Найдено мест: 1. Показано: 1.",
  );
  expect(nearbyRequests).toHaveLength(1);
  expect(nearbyRequests[0].searchParams.get("lat")).toBe("55.0302");
  expect(nearbyRequests[0].searchParams.get("lon")).toBe("82.9204");
  await expect(
    page.getByText("Поиск от выбранного адреса. Координаты взяты из OpenStreetMap."),
  ).toBeVisible();
  await expect(
    page.locator("article.place-card").filter({ hasText: PLACE.name }),
  ).toBeVisible();
  expect(await mapRegion.locator(".leaflet-overlay-pane path").count()).toBeGreaterThanOrEqual(2);
  await expect(mapRegion.locator(".leaflet-control-attribution")).toContainText(
    "OpenStreetMap",
  );
  await expectNoHorizontalOverflow(page);
});

test("map can show active lost-pet markers with approximate coordinates and recover from errors", async ({
  page,
}) => {
  let fail = true;
  let calls = 0;
  await mockBase(page);
  await page.route(/\/api\/v1\/lost-pet-reports(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    if (route.request().method() !== "GET") {
      await json(route, 405, { code: "method_not_allowed", message: "Method not allowed" });
      return;
    }
    calls += 1;
    const url = new URL(route.request().url());
    expect(url.searchParams.get("cityId")).toBe(CITY.id);
    expect(url.searchParams.get("limit")).toBe("50");
    if (fail) {
      await json(route, 500, { code: "internal_error", message: "Internal error" });
      return;
    }
    await json(route, 200, {
      items: [
        {
          id: "lost-map-1",
          reportType: "LOST",
          status: "ACTIVE",
          petName: "Бим",
          description: "Потерялся пёс около парка, очень ласковый.",
          approximateArea: "Район парка",
          approxLat: 55.03,
          approxLon: 82.92,
          eventAt: "2026-12-27T08:00:00Z",
          contact: "+7 913 000-00-01",
          cityId: CITY.id,
          cityName: CITY.name,
          dog: null,
          photo: null,
          author: null,
          createdAt: "2026-12-27T08:05:00Z",
          updatedAt: "2026-12-27T08:05:00Z",
          publishedAt: "2026-12-27T08:10:00Z",
          expiresAt: "2027-01-26T08:10:00Z",
          closedAt: null,
          extendedAt: null,
          moderatedAt: "2026-12-27T08:10:00Z",
          rejectionReason: null,
          rejectionComment: null,
          autoPublished: false,
        },
        {
          id: "lost-map-2",
          reportType: "FOUND",
          status: "ACTIVE",
          petName: null,
          description: "Найдена собака без координат, только текстовый ориентир.",
          approximateArea: "Район без координат",
          approxLat: null,
          approxLon: null,
          eventAt: "2026-12-27T08:00:00Z",
          contact: "@finder",
          cityId: CITY.id,
          cityName: CITY.name,
          dog: null,
          photo: null,
          author: null,
          createdAt: "2026-12-27T08:05:00Z",
          updatedAt: "2026-12-27T08:05:00Z",
          publishedAt: "2026-12-27T08:10:00Z",
          expiresAt: "2027-01-26T08:10:00Z",
          closedAt: null,
          extendedAt: null,
          moderatedAt: "2026-12-27T08:10:00Z",
          rejectionReason: null,
          rejectionComment: null,
          autoPublished: false,
        },
      ],
      total: 2,
      limit: 50,
      offset: 0,
    });
  });

  await page.goto("/map");
  await selectCity(page);
  const mapRegion = page.getByRole("region", {
    name: "Карта OpenStreetMap: точка поиска и найденные места",
  });
  await expect(mapRegion).toHaveClass(/leaflet-container/);
  const initialPaths = await mapRegion.locator(".leaflet-overlay-pane path").count();
  expect(calls).toBe(0);

  await page.getByLabel("Показать активные объявления о потеряшках").check();
  await expect(page.getByText(/Не удалось загрузить объявления:/)).toBeVisible();
  expect(calls).toBe(1);

  fail = false;
  await page.getByRole("button", { name: "Повторить" }).click();
  await expect(
    page.getByText("На карте объявлений: 1. Показаны только объявления с приблизительными координатами"),
  ).toBeVisible();
  expect(calls).toBe(2);
  await expect
    .poll(() => mapRegion.locator(".leaflet-overlay-pane path").count())
    .toBeGreaterThan(initialPaths);
  await expectNoHorizontalOverflow(page);
});

test("address search explains unavailable and empty results and can be retried", async ({
  page,
}) => {
  let mode: "error" | "empty" = "error";
  let geocodeCalls = 0;
  await mockBase(page);
  await page.route(/\/api\/v1\/geo\/search(\?.*)?$/, async (route) => {
    if (await preflight(route)) return;
    geocodeCalls += 1;
    if (mode === "error") {
      await json(route, 503, {
        code: "geocoding_unavailable",
        message: "Address search is temporarily unavailable",
      });
      return;
    }
    await json(route, 200, { results: [] });
  });

  await page.goto("/map");
  await selectCity(page);
  const addressInput = page.getByLabel("Адрес в городе Новосибирск");
  await addressInput.fill("Несуществующий переулок 99");
  await page.getByRole("button", { name: "Найти адрес" }).click();
  await expect(
    page.getByText(
      "Поиск по адресу временно недоступен. Попробуйте позже или выберите точку на карте.",
    ),
  ).toBeVisible();
  await expect(page.getByRole("button", { name: "Найти адрес" })).toBeEnabled();
  expect(geocodeCalls).toBe(1);

  mode = "empty";
  await page.getByRole("button", { name: "Найти адрес" }).click();
  await expect(
    page.getByText("Адрес не найден. Уточните запрос или выберите точку на карте другим способом."),
  ).toBeVisible();
  expect(geocodeCalls).toBe(2);
  await expect(page.locator(".place-results__summary")).toHaveCount(0);
  await expectNoHorizontalOverflow(page);
});
