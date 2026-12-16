import { expect, test } from '@playwright/test';
import { E2E } from '../playwright.config';

/** Parcours du lot 3 sans donnée : le consentement de mesure (15.6, MKT-01). */

test.describe('Consentement à la mesure (15.6)', () => {
  test.use({ storageState: { cookies: [], origins: [] } });

  test('rien n’est chargé avant la réponse du visiteur, et refuser tout garde la navigation simple', async ({
    page,
  }) => {
    const external: string[] = [];
    page.on('request', (request) => {
      const url = request.url();
      if (/googletagmanager|google-analytics|facebook\.net|facebook\.com/.test(url)) {
        external.push(url);
      }
    });
    await page.goto(`${E2E.site}/`);
    const banner = page.getByRole('dialog', { name: 'Vos choix sur la mesure et la publicité' });
    await expect(banner).toBeVisible();
    await expect(banner.getByLabel('Mesure d’audience')).not.toBeChecked();
    await expect(banner.getByLabel('Publicité')).not.toBeChecked();
    expect(external).toEqual([]);

    await banner.getByRole('button', { name: 'Tout refuser' }).click();
    await expect(banner).toBeHidden();
    expect(JSON.parse((await page.evaluate(() => localStorage.getItem('pm.consent')))!)).toEqual({
      analytics: false,
      ads: false,
    });
    // Le choix est gardé : le bandeau ne revient pas.
    await page.reload();
    await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible();
    await expect(banner).toBeHidden();
    expect(external).toEqual([]);
  });
});
