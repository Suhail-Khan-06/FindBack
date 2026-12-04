import { defineConfig, devices } from '@playwright/test'

/**
 * End-to-end tests run against a real FindBack (Spring Boot serving the built app + PostgreSQL with the
 * demo seed). Start it first, e.g. `docker compose up --build`, or see docs/TESTING.md for the no-Docker
 * route. Each test registers its own users, so the suite can be re-run against the same database.
 * The app limits registrations to 10 per IP per hour, so start it with
 * FINDBACK_SECURITY_REGISTRATIONSPERIPPERHOUR=1000 for E2E runs (CI does).
 */
const channel = process.env.PW_CHANNEL // e.g. "chrome" to use an installed Chrome instead of a download

export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['github'], ['html', { open: 'never' }]] : [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:8088',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'desktop', use: { ...devices['Desktop Chrome'], ...(channel ? { channel } : {}) }, testIgnore: /mobile\.spec\.ts/ },
    {
      name: 'mobile',
      use: { ...devices['Pixel 7'], ...(channel ? { channel } : {}) },
      testMatch: /mobile\.spec\.ts/,
    },
  ],
})
