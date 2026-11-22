import { defineConfig } from '@playwright/test';

/**
 * E2E-Tests der Prüfansicht (NFR-TST-5) gegen eine laufende Anwendung mit leerer Datenbank:
 * `RCI_E2E_URL=http://localhost:8080 npm run e2e`. Ohne installierten Playwright-Browser kann
 * `PLAYWRIGHT_CHROMIUM` auf eine vorhandene Chromium-Datei zeigen.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 90_000,
  workers: 1,
  use: {
    baseURL: process.env['RCI_E2E_URL'] ?? 'http://localhost:8080',
    viewport: { width: 1400, height: 950 },
    launchOptions: process.env['PLAYWRIGHT_CHROMIUM'] ? { executablePath: process.env['PLAYWRIGHT_CHROMIUM'] } : {},
  },
});
