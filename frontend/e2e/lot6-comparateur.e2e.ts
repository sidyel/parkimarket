import { expect, test } from '@playwright/test';

/**
 * Lot 6, étape 6.10 (F-CLI-18) : le comparateur est utilisable sur un téléphone de 360 px de large : la page ne déborde
 * pas, la barre de sélection et le tableau sont visibles, les boutons restent faciles à toucher.
 */
test.use({ viewport: { width: 360, height: 740 } });

test('comparer deux véhicules sur un écran de 360 px', async ({ page, request }) => {
  const search = await request.get('/api/v1/public/listings?type=LOCATION');
  const items: { id: string; title: string }[] = (await search.json()).items ?? [];
  expect(items.length, 'une annonce publiée par les parcours précédents').toBeGreaterThan(0);

  await page.goto('/location-voiture');
  const buttons = page.locator('[data-compare-toggle]');
  await expect(buttons.first()).toBeVisible();
  // L'écran de la recherche est rendu côté serveur : on attend que l'application soit active avant de cliquer.
  await expect(async () => {
    await buttons.first().click();
    await expect(page.locator('[data-compare-bar]')).toBeVisible({ timeout: 1000 });
  }).toPass();
  if ((await buttons.count()) > 1) {
    await buttons.nth(1).click();
  }
  const box = await buttons.first().boundingBox();
  expect(box!.height).toBeGreaterThanOrEqual(44);

  await page.locator('[data-compare-go]').click();
  await expect(page).toHaveURL(/\/comparateur$/);
  await expect(page.locator('[data-compare-table]')).toBeVisible();
  expect(await page.locator('[data-compare-column]').count()).toBeGreaterThan(0);

  // La page elle-même ne défile pas horizontalement : seul le tableau défile dans son cadre.
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBeLessThanOrEqual(0);
  // Les libellés restent visibles à gauche pendant le défilement.
  await expect(page.locator('.compare__label').first()).toBeVisible();
});
