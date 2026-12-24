import { expect, test } from '@playwright/test';

/**
 * Lot 6, étape 6.8 (F-PRO-65) : la vue d'une annonce est signalée par le navigateur, jamais par le rendu serveur
 * (qui compterait aussi les robots), et sans aucune donnée envoyée à part l'annonce.
 */
test('ouvrir une fiche dans le navigateur signale une vue ; le rendu serveur n’en signale pas', async ({
  browser,
  request,
}) => {
  const search = await request.get('/api/v1/public/listings?type=LOCATION');
  const first = (await search.json()).items?.[0];
  expect(first, 'une annonce publiée par les parcours précédents').toBeTruthy();

  // Le rendu serveur (page demandée sans navigateur) ne compte rien : on vérifie qu'il n'appelle pas le signal.
  const html = await (await request.get(first.path)).text();
  expect(html).not.toContain('/view"');

  const page = await browser.newPage();
  const signalled = page.waitForResponse(
    (response) =>
      response.url().endsWith(`/api/v1/public/listings/${first.id}/view`) &&
      response.request().method() === 'POST',
  );
  await page.goto(first.path);
  expect((await signalled).status()).toBe(204);
  await page.close();
});
