import { defineConfig } from '@playwright/test';

/**
 * Parcours de bout en bout : une API et un site de développement dédiés (ports 8081 et 4201), sur une
 * base `parkimarket_e2e` recréée à chaque lancement. La base de développement n'est jamais touchée.
 * Prérequis : `docker compose up -d` (PostgreSQL et Mailpit).
 */
export const E2E = {
  api: 'http://localhost:8081',
  site: 'http://localhost:4201',
  mailpit: process.env['MAILPIT_URL'] || 'http://localhost:8025',
  adminPhone: '+221781234500',
  adminPassword: 'Initial2026',
  /** Choisi par le premier parcours, à la connexion imposée. */
  adminNewPassword: 'Choisi2026',
} as const;

export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts',
  // Les parcours partagent une base : un seul à la fois, dans l'ordre.
  workers: 1,
  fullyParallel: false,
  retries: process.env['CI'] ? 1 : 0,
  timeout: 60_000,
  expect: { timeout: 15_000 },
  reporter: process.env['CI'] ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: E2E.site,
    locale: 'fr-FR',
    timezoneId: 'Africa/Dakar',
    // En local, on peut utiliser le navigateur installé : PW_CHANNEL=msedge.
    channel: process.env['PW_CHANNEL'] || undefined,
    trace: 'retain-on-failure',
    // Le bandeau de consentement (15.6) est déjà refusé : il ne masque pas les boutons des parcours.
    storageState: {
      cookies: [],
      origins: [
        {
          origin: 'http://localhost:4201',
          localStorage: [
            { name: 'pm.consent', value: JSON.stringify({ analytics: false, ads: false }) },
          ],
        },
      ],
    },
  },
  webServer: [
    {
      command: 'node e2e/support/start-backend.mjs',
      url: `${E2E.api}/actuator/health`,
      timeout: 300_000,
      reuseExistingServer: false,
      stdout: 'pipe',
      stderr: 'pipe',
    },
    {
      command: 'npm run build && node e2e/support/serve-ssr.mjs',
      url: E2E.site,
      timeout: 300_000,
      reuseExistingServer: false,
      // Le site compilé, comme en production : « ng serve » dépassait la mémoire des exécuteurs de la CI.
      env: { API_INTERNAL_URL: E2E.api, NODE_OPTIONS: '--max-old-space-size=3072' },
    },
  ],
});
