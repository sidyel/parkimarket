import { expect, test } from '@playwright/test';
import { E2E } from '../playwright.config';
import { lastCodeSentTo } from './support/mailbox';

/** Parcours du lot 1 : comptes, mot de passe imposé au premier administrateur, modules. */

test.describe('Client (F-CLI-01, F-CLI-02, F-CLI-04, SEC-03)', () => {
  const stamp = Date.now().toString().slice(-6);
  const phone = `+33612${stamp}`;
  const email = `parcours.${stamp}@example.sn`;
  const password = 'Parcours2026';

  test('s’inscrit avec un code reçu par e-mail, se connecte puis voit son compte', async ({
    page,
  }) => {
    await page.goto('/inscription');
    await page.locator('[formcontrolname=firstName]').fill('Awa');
    await page.locator('[formcontrolname=lastName]').fill('Diop');
    await page.locator('[formcontrolname=country]').selectOption('FR');
    await page.locator('[formcontrolname=phone]').fill(`612${stamp}`);
    await page.locator('[formcontrolname=email]').fill(email);
    await page.locator('[formcontrolname=password]').fill(password);
    await page.getByRole('button', { name: 'Créer mon compte' }).click();

    // L'envoi du courriel peut prendre une quinzaine de secondes sur certains postes (SMTP local).
    await expect(page).toHaveURL(/\/verification/, { timeout: 60_000 });
    await page.locator('[formcontrolname=code]').fill(await lastCodeSentTo(email));
    await page.getByRole('button', { name: 'Valider mon compte' }).click();
    await expect(page.getByRole('heading', { name: 'Votre compte est validé' })).toBeVisible();

    await page.getByRole('link', { name: 'Me connecter' }).click();
    await page.locator('[formcontrolname=identifier]').fill(phone);
    await page.locator('[formcontrolname=password]').fill(password);
    await page.getByRole('button', { name: 'Me connecter' }).click();

    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole('link', { name: 'Awa' })).toBeVisible();
    await page.getByRole('link', { name: 'Awa' }).click();
    await expect(page.getByRole('heading', { name: 'Mon compte', level: 1 })).toBeVisible();
    await expect(page.getByText(phone)).toBeVisible();
  });

  test('ne voit pas l’espace des modules et l’API le lui refuse (SEC-03)', async ({
    page,
    request,
  }) => {
    await page.goto('/connexion');
    await page.locator('[formcontrolname=identifier]').fill(phone);
    await page.locator('[formcontrolname=password]').fill(password);
    await page.getByRole('button', { name: 'Me connecter' }).click();
    await expect(page.getByRole('link', { name: 'Awa' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Administration' })).toHaveCount(0);

    await page.goto('/admin/modules');
    await expect(page).toHaveURL(/\/$/);

    // Sans jeton, l'API refuse aussi (le masquage côté Angular ne protège rien).
    const refused = await request.get(`${E2E.api}/api/v1/admin/features`);
    expect(refused.status()).toBe(401);
  });

  test('un mot de passe faux est refusé sans révéler le compte (F-CLI-02)', async ({ page }) => {
    await page.goto('/connexion');
    await page.locator('[formcontrolname=identifier]').fill(phone);
    await page.locator('[formcontrolname=password]').fill('Mauvais2026');
    await page.getByRole('button', { name: 'Me connecter' }).click();

    await expect(page.getByRole('alert')).toBeVisible();
    await expect(page).toHaveURL(/\/connexion/);
  });
});

test.describe('Premier administrateur (SEC-01, 9.7, F-ADM-53)', () => {
  const next = E2E.adminNewPassword;

  test('change son mot de passe à la première connexion puis règle les modules', async ({
    page,
  }) => {
    await page.goto('/connexion');
    await page.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await page.locator('[formcontrolname=password]').fill(E2E.adminPassword);
    await page.getByRole('button', { name: 'Me connecter' }).click();

    // Tant que le mot de passe n'est pas changé, rien d'autre n'est accessible.
    await expect(page).toHaveURL(/\/changer-mot-de-passe/);
    await expect(
      page.getByText('Choisissez un nouveau mot de passe avant de continuer.'),
    ).toBeVisible();
    await page.goto('/admin/modules');
    await expect(page).toHaveURL(/\/changer-mot-de-passe/);

    await page.locator('[formcontrolname=current]').fill(E2E.adminPassword);
    await page.locator('[formcontrolname=next]').fill(next);
    await page.locator('[formcontrolname=confirmation]').fill(next);
    await page.getByRole('button', { name: 'Enregistrer mon mot de passe' }).click();
    await expect(page.getByText('Votre mot de passe est changé.')).toBeVisible();

    // L'ancien mot de passe ne marche plus ; le nouveau, oui.
    await page.getByRole('link', { name: 'Administration' }).click();
    await page.getByRole('link', { name: 'Modules' }).click();
    await expect(page).toHaveURL(/\/admin\/modules/);
    await expect(page.getByRole('heading', { name: 'Modules', level: 1 })).toBeVisible();
    await expect(page.locator('input[type=checkbox]')).toHaveCount(6);

    // Les modules sans code sont grisés avec leur lot et ne s'activent pas.
    for (const [name, lot] of [
      ['subscriptions', 6],
      ['promotions', 6],
      ['tenders', 7],
      ['imports', 8],
    ] as const) {
      await expect(page.locator(`#module-${name}`)).toBeDisabled();
      await expect(page.locator(`#module-${name}`)).not.toBeChecked();
      await expect(
        page.locator('li').filter({ has: page.locator(`#module-${name}`) }),
      ).toContainText(`Disponible au lot ${lot}`);
    }

    // Un mode de paiement se coupe, l'autre devient intouchable (au moins un reste actif).
    const direct = page.locator('#module-paymentDirect');
    const secure = page.locator('#module-paymentSecure');
    await expect(direct).toBeChecked();
    await direct.uncheck();
    await expect(secure).toBeDisabled();
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page.getByText('Modifications enregistrées.')).toBeVisible();

    await page.reload();
    await expect(page.locator('#module-paymentDirect')).not.toBeChecked();
    await expect(page.locator('#module-paymentSecure')).toBeChecked();
    await expect(page.locator('#module-paymentSecure')).toBeDisabled();

    // Le public voit l'état enregistré, sans redéploiement.
    const publicState = await page.request.get(`${E2E.site}/api/v1/public/features`);
    expect((await publicState.json()).paymentDirect).toBe(false);

    await page.locator('#module-paymentDirect').check();
    await page.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(page.getByText('Modifications enregistrées.')).toBeVisible();
    await expect(page.locator('#module-paymentSecure')).toBeEnabled();
  });

  test('se reconnecte avec le nouveau mot de passe, sans changement imposé', async ({ page }) => {
    await page.goto('/connexion');
    await page.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await page.locator('[formcontrolname=password]').fill(E2E.adminPassword);
    await page.getByRole('button', { name: 'Me connecter' }).click();
    await expect(page.getByRole('alert')).toBeVisible();

    await page.locator('[formcontrolname=password]').fill(next);
    await page.getByRole('button', { name: 'Me connecter' }).click();
    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole('link', { name: 'Administration' })).toBeVisible();
  });
});
