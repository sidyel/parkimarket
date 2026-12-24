import { expect, test } from '@playwright/test';

/** Lot 6, étapes 6.4 et 6.4 bis (SEO-02, SEO-20) : une seule adresse par page ville, rendue côté serveur. */
test('les pages ville et ville × catégorie ont l’adresse de SEO-02, les autres redirigent en 301', async ({
  request,
}) => {
  const page = await request.get('/location-4x4/dakar');
  expect(page.status()).toBe(200);
  const html = await page.text();
  expect(html).toContain('Location 4x4 à Dakar');
  expect(html).toMatch(/<link[^>]+rel="canonical"[^>]+href="[^"]*\/location-4x4\/dakar"/);
  expect(html).toMatch(/<meta[^>]+name="robots"[^>]+content="(no)?index, follow"/);

  expect((await request.get('/location-voiture/dakar')).status()).toBe(200);
  expect((await request.get('/voiture-a-vendre/dakar')).status()).toBe(200);

  // Adresses de l'étape 6.4 : 301 vers l'adresse de SEO-02.
  const moved = await request.get('/location/4x4/dakar', { maxRedirects: 0 });
  expect(moved.status()).toBe(301);
  expect(moved.headers()['location']).toContain('/location-4x4/dakar');
  const sale = await request.get('/vente/4x4/dakar', { maxRedirects: 0 });
  expect(sale.status()).toBe(301);
  expect(sale.headers()['location']).toContain('/voiture-a-vendre/dakar');

  expect((await request.get('/location-vaisseau/dakar')).status()).toBe(404);
});

/** SEO-04, MKT-13 : la fiche d'une annonce déclare l'image de partage générée, dans le HTML rendu par le serveur. */
test('la fiche d’une annonce porte og:image vers l’image générée', async ({ request }) => {
  const search = await request.get('/api/v1/public/listings?type=LOCATION');
  const first = (await search.json()).items?.[0];
  expect(first, 'une annonce publiée par les parcours précédents').toBeTruthy();

  const html = await (await request.get(first.path)).text();
  const image = new RegExp(
    `<meta[^>]+property="og:image"[^>]+content="[^"]*/api/v1/public/listings/${first.id}/share-image"`,
  );
  expect(html).toMatch(image);
  expect(html).toMatch(/<meta[^>]+name="twitter:card"[^>]+content="summary_large_image"/);

  const png = await request.get(`/api/v1/public/listings/${first.id}/share-image`);
  expect(png.status()).toBe(200);
  expect(png.headers()['content-type']).toBe('image/png');
});
