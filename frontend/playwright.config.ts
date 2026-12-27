import { defineConfig, devices } from "@playwright/test";

export default defineConfig({
  testDir: "./tests",
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 2 : 0,
  reporter: "line",
  // Next dev compiles routes lazily; under a fully parallel run the first
  // navigation to a route can take longer than the 5s default.
  expect: { timeout: 15_000 },
  use: {
    baseURL: "http://127.0.0.1:3000",
    trace: "retain-on-failure",
  },
  projects: [
    { name: "chromium-mobile", use: { ...devices["iPhone 13"], browserName: "chromium" } },
    { name: "chromium-desktop", use: { ...devices["Desktop Chrome"] } },
  ],
  webServer: {
    command: "npm run dev -- --hostname 127.0.0.1 --port 3000",
    url: "http://127.0.0.1:3000",
    env: {
      // Automated tests never hit public OSM tile servers; the map still renders
      // markers, controls and attribution with the tile layer disabled.
      NEXT_PUBLIC_MAP_TILE_URL: "",
    },
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
  },
});
