import { defineConfig } from '@playwright/test';

/**
 * Browser tests of F-002 (AC-8.1, 8.6, 2.2, 2.4). They need a RUNNING stack and do not start one:
 *   backend (local profile, own database) on :8080, the PRODUCTION build of the web app (`next build`, `next start`) on :3000,
 *   Mailpit on :8025 (the login code is read from there). See web/README.md.
 * They use the installed Google Chrome (`channel: 'chrome'`), so no browser is downloaded.
 */
export default defineConfig({
  testDir: './e2e',
  globalSetup: './e2e/global-setup.ts',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 180_000,
  reporter: process.env.CI ? [['list'], ['github']] : [['list']],
  outputDir: 'test-results',
  use: {
    baseURL: process.env.E2E_WEB_URL ?? 'http://localhost:3000',
    channel: process.env.E2E_BROWSER_CHANNEL ?? 'chrome',
    // In CI a failed test keeps its trace and a screenshot (artifact of the e2e job); locally nothing is kept (B-009)
    trace: process.env.CI ? 'retain-on-failure' : 'off',
    screenshot: process.env.CI ? 'only-on-failure' : 'off',
  },
});
