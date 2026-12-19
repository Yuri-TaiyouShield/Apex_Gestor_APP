import { defineConfig } from '@playwright/test';

const configuredChannel = process.env.PLAYWRIGHT_CHANNEL !== undefined
  ? process.env.PLAYWRIGHT_CHANNEL.trim()
  : 'chrome';

export default defineConfig({
  testDir: './e2e',
  outputDir: process.env.APEX_E2E_OUTPUT_DIR || 'test-results',
  fullyParallel: false,
  workers: 1,
  timeout: 90_000,
  expect: { timeout: 10_000 },
  reporter: [
    ['list'],
    ['html', { open: 'never', outputFolder: process.env.APEX_E2E_REPORT_DIR || 'playwright-report' }],
    ['json', { outputFile: `${process.env.APEX_E2E_REPORT_DIR || 'playwright-report'}/results.json` }]
  ],
  use: {
    baseURL: process.env.APEX_E2E_BASE_URL || 'http://127.0.0.1:4200',
    ...(configuredChannel && configuredChannel !== 'none' ? { channel: configuredChannel } : {}),
    headless: true,
    launchOptions: {
      args: ['--disable-dev-shm-usage']
    },
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'off'
  }
});
