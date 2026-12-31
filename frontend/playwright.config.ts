import { defineConfig, devices } from '@playwright/test'

// Runs against the whole Compose application, which has to be up: e2e/globalSetup.ts checks it.
export default defineConfig({
  testDir: 'e2e',
  globalSetup: './e2e/globalSetup.ts',
  // The API allows 50 requests per minute for each IP, and every browser here has the same one.
  workers: 1,
  timeout: 90_000,
  expect: { timeout: 10_000 },
  forbidOnly: !!process.env.CI,
  reporter: 'list',
  use: {
    // Not configurable: the realm only accepts redirects to this address.
    baseURL: 'http://localhost:8080',
    // A trace has the tokens of a test account; test-results/ is not versioned.
    trace: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
})
