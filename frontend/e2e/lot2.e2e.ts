import { expect, test } from '@playwright/test';
import { E2E } from '../playwright.config';

/** Parcours du lot 2. Il suit ceux du lot 1, qui ont changé le mot de passe de l'administrateur. */

test.describe('Référentiels (F-ADM-23)', () => {
  test('l’administrateur ajoute une marque et un modèle, visibles aussitôt', async ({ page }) => {
    await page.goto('/connexion');
    await page.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await page.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await page.getByRole('button', { name: 'Me connecter' }).click();
    await page.getByRole('link', { name: 'Administration' }).click();
    await expect(page.getByRole('heading', { name: 'Référentiels', level: 1 })).toBeVisible();
    await expect(page.getByText('Toyota', { exact: true })).toBeVisible();

    await page.locator('[formcontrolname=name]').fill('Chery');
    await page.getByRole('button', { name: 'Ajouter' }).click();
    await expect(page.getByRole('button', { name: 'Modifier Chery' })).toBeVisible();

    await page.getByRole('button', { name: 'Modèles' }).click();
    await page.getByRole('combobox', { name: 'Marque' }).selectOption({ label: 'Chery' });
    await page.locator('[formcontrolname=name]').fill('Tiggo 4');
    await page.locator('[formcontrolname=categoryId]').selectOption({ label: 'SUV' });
    await page.getByRole('button', { name: 'Ajouter' }).click();
    await expect(page.getByRole('button', { name: 'Modifier Tiggo 4' })).toBeVisible();

    const brands = await page.request.get(`${E2E.site}/api/v1/public/referentials/brands`);
    expect(JSON.stringify(await brands.json())).toContain('Chery');
  });
});
