import { expect, test } from '@playwright/test';

/** Lot 6, étape 6.4 (SEO-20) : pages ville × catégorie rendues côté serveur. */
test('une page ville × catégorie est rendue côté serveur, une inconnue est introuvable', async ({
  request,
}) => {
  const page = await request.get('/location/4x4/dakar');
  expect(page.status()).toBe(200);
  const html = await page.text();
  expect(html).toContain('Location 4x4 à Dakar');
  expect(html).toMatch(/<link[^>]+rel="canonical"[^>]+\/location\/4x4\/dakar"/);
  expect(html).toMatch(/<meta[^>]+name="robots"[^>]+content="(no)?index, follow"/);

  expect((await request.get('/vente/4x4/dakar')).status()).toBe(200);
  expect((await request.get('/location/vaisseau/dakar')).status()).toBe(404);
  expect((await request.get('/location/4x4/atlantide')).status()).toBe(404);
});
