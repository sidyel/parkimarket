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

test.describe('Administration (F-ADM-01, F-ADM-30, F-ADM-31, F-ADM-50, F-ADM-53)', () => {
  test('indicateurs, export des transactions, taux en pourcentage, paramètre et journal', async ({
    page,
  }) => {
    test.setTimeout(120_000);
    await page.goto('/connexion');
    await page.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await page.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await page.getByRole('button', { name: 'Me connecter' }).click();
    await page.getByRole('link', { name: 'Administration' }).click();
    const refuse = page.getByRole('button', { name: 'Tout refuser' });
    if (await refuse.isVisible()) {
      await refuse.click();
    }

    await page.getByRole('link', { name: 'Tableau de bord' }).click();
    await expect(page.locator('[data-indicator=onlineVolume]')).toContainText('FCFA');
    await expect(page.locator('[data-indicator=activeParkings] dd')).not.toBeEmpty();

    await page.getByRole('link', { name: 'Transactions' }).click();
    await expect(page.locator('[data-transactions-total]')).toBeVisible();
    const download = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Exporter en CSV' }).click();
    expect((await download).suggestedFilename()).toBe('transactions.csv');

    // Un taux programmé, puis retiré : les autres parcours gardent leurs taux.
    await page.getByRole('link', { name: 'Commissions' }).click();
    await expect(page.locator('[data-rate-row]').first()).toBeVisible();
    await page.locator('[data-rate-input]').fill('12,5');
    await page.locator('input[name=date]').fill('2099-01-01');
    await page.getByRole('button', { name: 'Enregistrer le taux' }).click();
    const scheduled = page.locator('[data-rate-row]', { hasText: 'Programmé' });
    await expect(scheduled).toContainText('12,5');
    await scheduled.getByRole('button', { name: 'Retirer' }).click();
    await scheduled.getByRole('button', { name: 'Confirmer' }).click();
    await expect(scheduled).toHaveCount(0);

    await page.getByRole('link', { name: 'Paramètres' }).click();
    const hold = page.locator('[data-setting="sale.hold_hours"]');
    await expect(hold).toHaveValue('72');
    await hold.fill('48');
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page.getByText('Paramètres enregistrés.')).toBeVisible();

    await page.getByRole('link', { name: 'Journal' }).click();
    await page.locator('[data-audit-action]').fill('SETTING_UPDATED');
    await page.getByRole('button', { name: 'Filtrer' }).click();
    const line = page.locator('[data-audit-row]').first();
    await line.getByText('Voir').click();
    await expect(line).toContainText('sale.hold_hours');
    await expect(line).toContainText('48');

    await page.getByRole('link', { name: 'Paramètres' }).click();
    await hold.fill('72');
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page.getByText('Paramètres enregistrés.')).toBeVisible();
  });
});
