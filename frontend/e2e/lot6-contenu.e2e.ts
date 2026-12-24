import { expect, Page, test } from '@playwright/test';
import { E2E } from '../playwright.config';

/**
 * Lot 6, étape 6.1 : pages de contenu (F-ADM-51, SEO-21). L'administrateur écrit et publie les CGU et un guide ;
 * le public les lit, le pied de page les propose et l'inscription mentionne l'acceptation (F-CLI-01).
 */

/** Navigation sans rechargement : un rechargement complet passe par le rendu serveur, qui ne connaît pas la session. */
async function open(page: Page, path: string): Promise<void> {
  await page.evaluate((url) => {
    history.pushState({}, '', url);
    dispatchEvent(new PopStateEvent('popstate'));
  }, path);
}

test('l’administrateur publie les CGU et un guide, le public les lit', async ({ browser }) => {
  const admin = await browser.newPage();
  await admin.goto('/connexion');
  await admin.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
  await admin.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
  await admin.getByRole('button', { name: 'Me connecter' }).click();
  await admin.getByRole('link', { name: 'Administration' }).click();

  // Avant publication : la page n'existe pas pour le public et l'inscription ne mentionne rien.
  const visitor = await browser.newPage();
  await visitor.goto('/cgu');
  await expect(visitor.getByRole('heading', { name: 'Cette page n’existe pas.' })).toBeVisible();
  await visitor.goto('/inscription');
  await expect(visitor.locator('[data-terms]')).toHaveCount(0);

  // Les CGU : texte écrit puis publié.
  await open(admin, '/admin/pages');
  await admin.getByRole('link', { name: /Conditions générales d.utilisation/ }).click();
  // Le formulaire se remplit à l'arrivée de la page : on attend avant d'écrire.
  await expect(admin.locator('[data-title]')).toHaveValue(/Conditions générales d.utilisation/);
  await admin.locator('textarea').fill('## Article 1\n\nTexte des CGU de test <b>pas de HTML</b>');
  await admin.getByLabel('Publier cette page').check();
  await admin.getByRole('button', { name: 'Enregistrer' }).click();
  await expect(admin.getByRole('status')).toContainText('Page enregistrée.');

  await visitor.goto('/cgu');
  await expect(visitor.getByRole('heading', { name: 'Article 1' })).toBeVisible();
  await expect(visitor.locator('.content__body')).toContainText('<b>pas de HTML</b>');
  await expect(visitor.locator('.content__body b')).toHaveCount(0);
  await expect(visitor).toHaveTitle(/Conditions générales d.utilisation/);

  // Le pied de page propose la page ; l'inscription affiche l'acceptation sans case à cocher.
  await expect(
    visitor
      .getByRole('contentinfo')
      .getByRole('link', { name: /Conditions générales d.utilisation/ }),
  ).toBeVisible();
  await visitor.goto('/inscription');
  await expect(visitor.locator('[data-terms]')).toContainText('En vous inscrivant, vous acceptez');
  await expect(visitor.locator('input[type=checkbox]')).toHaveCount(0);

  // Un guide : l'adresse se préremplit d'après le titre.
  await open(admin, '/admin/pages');
  await admin.getByRole('link', { name: 'Nouveau guide' }).click();
  // Avant la fin de l'hydratation la saisie peut être perdue : on recommence jusqu'à ce que l'adresse se remplisse.
  await expect(async () => {
    await admin.locator('[data-title]').fill('');
    await admin.locator('[data-title]').fill('Louer une voiture à l’aéroport AIBD');
    await expect(admin.locator('[data-slug]')).toHaveValue('louer-une-voiture-a-l-aeroport-aibd', {
      timeout: 1_500,
    });
  }).toPass({ timeout: 20_000 });
  await admin.locator('textarea').fill('Conseils pour louer à l’aéroport.');
  await admin.getByLabel('Publier cette page').check();
  await admin.getByRole('button', { name: 'Enregistrer' }).click();
  // La création renvoie vers la page du guide : on attend cette adresse avant de lire côté public.
  await expect(admin).toHaveURL(/\/admin\/pages\/[0-9a-f-]{36}$/);
  await expect(admin.locator('[data-title]')).toHaveValue('Louer une voiture à l’aéroport AIBD');

  await visitor.goto('/guides');
  await visitor.getByRole('link', { name: 'Louer une voiture à l’aéroport AIBD' }).click();
  await expect(visitor).toHaveURL(/\/guides\/louer-une-voiture-a-l-aeroport-aibd$/);
  await expect(visitor.locator('.content__body')).toContainText('Conseils pour louer');

  // Remise en brouillon des CGU pour ne pas changer les autres parcours.
  await open(admin, '/admin/pages');
  await admin.getByRole('link', { name: /Conditions générales d.utilisation/ }).click();
  // Le formulaire se remplit à l'arrivée de la page : on attend avant d'écrire.
  await expect(admin.locator('[data-title]')).toHaveValue(/Conditions générales d.utilisation/);
  await admin.getByLabel('Publier cette page').uncheck();
  await admin.getByRole('button', { name: 'Enregistrer' }).click();
  await expect(admin.getByRole('status')).toContainText('Page enregistrée.');
  await visitor.close();
  await admin.close();
});
