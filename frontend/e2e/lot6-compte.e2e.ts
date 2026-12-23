import { expect, Page, test } from '@playwright/test';
import { lastSmsTo } from './support/sms';

/** Lot 6, étape 6.2 : suppression du compte (F-CLI-06). Le compte supprimé ne peut plus se connecter. */

const PASSWORD = 'Parcours2026';

async function register(page: Page, firstName: string, local: string): Promise<void> {
  await page.goto('/inscription');
  await page.locator('[formcontrolname=firstName]').fill(firstName);
  await page.locator('[formcontrolname=lastName]').fill('Ndiaye');
  await page.locator('[formcontrolname=phone]').fill(local);
  await page.locator('[formcontrolname=password]').fill(PASSWORD);
  await page.getByRole('button', { name: 'Créer mon compte' }).click();
  const sms = await lastSmsTo(`+221${local}`, /^(?!.*invité).*\b\d{6}\b/);
  await page.locator('[formcontrolname=code]').fill(/\b(\d{6})\b/.exec(sms)![1]);
  await page.getByRole('button', { name: 'Valider mon compte' }).click();
  await page.getByRole('link', { name: 'Me connecter' }).click();
  await page.locator('[formcontrolname=identifier]').fill(`+221${local}`);
  await page.locator('[formcontrolname=password]').fill(PASSWORD);
  await page.getByRole('button', { name: 'Me connecter' }).click();
  await expect(page.getByRole('link', { name: firstName })).toBeVisible();
}

test('un client sans rien en cours supprime son compte, puis ne peut plus se connecter', async ({
  page,
}) => {
  const local = '776001234';
  await register(page, 'Mariama', local);

  await page.getByRole('link', { name: 'Mariama' }).click();
  await page.locator('[data-delete-start]').click();
  await page.locator('pm-delete-account-section input[type=password]').fill('Mauvais2026x');
  await page.locator('[data-delete-confirm]').click();
  await expect(page.locator('pm-delete-account-section [role=alert]')).toBeVisible();

  await page.locator('pm-delete-account-section input[type=password]').fill(PASSWORD);
  await page.locator('[data-delete-confirm]').click();
  await expect(page).toHaveURL(/\/$/);

  await page.goto('/connexion');
  await page.locator('[formcontrolname=identifier]').fill(`+221${local}`);
  await page.locator('[formcontrolname=password]').fill(PASSWORD);
  await page.getByRole('button', { name: 'Me connecter' }).click();
  await expect(page.getByRole('alert')).toBeVisible();
  await expect(page).toHaveURL(/connexion/);
});
