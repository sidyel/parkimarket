import { expect, test } from '@playwright/test';
import { existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';

/** Lot 6, étape 6.3 (UX-20, 15.6) : aucune requête vers Google avant le consentement, polices servies par nous. */
test('l’accueil charge Syne et Figtree depuis le site, sans appel à Google', async ({ page }) => {
  const requests: string[] = [];
  page.on('request', (request) => requests.push(request.url()));

  await page.goto('/');
  await page.evaluate(() => document.fonts.ready);

  const external = requests.filter((url) => /google|gstatic|googletagmanager|facebook/.test(url));
  expect(external).toEqual([]);
  expect(requests.some((url) => url.includes('/fonts/figtree-latin-wght-normal.woff2'))).toBe(true);
  const loaded = await page.evaluate(() =>
    [...document.fonts].filter((face) => face.status === 'loaded').map((face) => face.family),
  );
  expect(loaded.join(' ')).toMatch(/Figtree/);
});

test('la page de départ et les styles ne citent aucune adresse de Google, et les fichiers de polices existent', () => {
  const root = resolve(__dirname, '..');
  const html = readFileSync(resolve(root, 'src/index.html'), 'utf8');
  const css = readFileSync(resolve(root, 'src/styles/fonts.css'), 'utf8');
  const files = [...css.matchAll(/url\(["']?\/fonts\/([^"')]+)["']?\)/g)].map((match) => match[1]);

  expect(html).not.toMatch(/googleapis|gstatic/);
  expect(css).not.toMatch(/https?:\/\//);
  expect(files).toHaveLength(4);
  for (const file of files) {
    expect(existsSync(resolve(root, 'public/fonts', file))).toBe(true);
  }
  expect(existsSync(resolve(root, 'public/fonts/LICENSE-Syne.txt'))).toBe(true);
  expect(existsSync(resolve(root, 'public/fonts/LICENSE-Figtree.txt'))).toBe(true);
});
