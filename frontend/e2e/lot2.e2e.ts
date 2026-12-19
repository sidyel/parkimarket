import { expect, type Locator, test } from '@playwright/test';
import { E2E } from '../playwright.config';
import { lastCodeSentTo } from './support/mailbox';

/** Parcours du lot 2. Il suit ceux du lot 1, qui ont changé le mot de passe de l'administrateur. */

test.describe('Référentiels (F-ADM-23)', () => {
  test('l’administrateur ajoute une marque et un modèle, visibles aussitôt', async ({ page }) => {
    await page.goto('/connexion');
    await page.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await page.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await page.getByRole('button', { name: 'Me connecter' }).click();
    await page.getByRole('link', { name: 'Administration' }).click();
    await page.getByRole('link', { name: 'Référentiels' }).click();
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

test.describe('Gestion des utilisateurs (F-ADM-10)', () => {
  test('la suspension coupe aussitôt l’accès d’un client connecté', async ({ browser, page }) => {
    const stamp = Date.now().toString().slice(-6);
    const email = `suspension.${stamp}@example.sn`;
    const password = 'Parcours2026';

    await page.goto('/inscription');
    await page.locator('[formcontrolname=firstName]').fill('Binta');
    await page.locator('[formcontrolname=lastName]').fill('Fall');
    await page.locator('[formcontrolname=country]').selectOption('FR');
    await page.locator('[formcontrolname=phone]').fill(`613${stamp}`);
    await page.locator('[formcontrolname=email]').fill(email);
    await page.locator('[formcontrolname=password]').fill(password);
    await page.getByRole('button', { name: 'Créer mon compte' }).click();
    await page.locator('[formcontrolname=code]').fill(await lastCodeSentTo(email));
    await page.getByRole('button', { name: 'Valider mon compte' }).click();
    await page.getByRole('link', { name: 'Me connecter' }).click();
    await page.locator('[formcontrolname=identifier]').fill(`+33613${stamp}`);
    await page.locator('[formcontrolname=password]').fill(password);
    await page.getByRole('button', { name: 'Me connecter' }).click();
    await expect(page.getByRole('link', { name: 'Binta' })).toBeVisible();

    const context = await browser.newContext();
    const admin = await context.newPage();
    await admin.goto('/connexion');
    await admin.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await admin.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await admin.getByRole('button', { name: 'Me connecter' }).click();
    await admin.getByRole('link', { name: 'Administration' }).click();
    await admin.getByRole('link', { name: 'Utilisateurs' }).click();
    await admin.locator('[formcontrolname=q]').fill(`613${stamp}`);
    await admin.getByRole('button', { name: 'Rechercher' }).click();
    await admin.getByRole('link', { name: 'Binta Fall' }).click();
    await admin.getByRole('button', { name: 'Suspendre le compte' }).click();
    await admin.locator('[formcontrolname=reason]').fill('Parcours de test');
    await admin.getByRole('button', { name: 'Confirmer la suspension' }).click();
    await expect(admin.getByRole('button', { name: 'Réactiver le compte' })).toBeVisible();

    // La page du client appelle de nouveau l'API : refus, et retour à la connexion.
    await page.goto('/mon-compte');
    await expect(page).toHaveURL(/\/connexion/);
    await context.close();
  });
});

test.describe('Demande d’établissement (F-PRO-01, F-PRO-12)', () => {
  test('un client dépose sa demande, l’administrateur la valide', async ({ browser, page }) => {
    // Long parcours : établissement, véhicule, annonce, modération.
    test.setTimeout(360_000);
    const stamp = Date.now().toString().slice(-6);
    const email = `etablissement.${stamp}@example.sn`;
    const password = 'Parcours2026';

    await page.goto('/inscription');
    await page.locator('[formcontrolname=firstName]').fill('Cheikh');
    await page.locator('[formcontrolname=lastName]').fill('Sow');
    await page.locator('[formcontrolname=country]').selectOption('FR');
    await page.locator('[formcontrolname=phone]').fill(`614${stamp}`);
    await page.locator('[formcontrolname=email]').fill(email);
    await page.locator('[formcontrolname=password]').fill(password);
    await page.getByRole('button', { name: 'Créer mon compte' }).click();
    await page.locator('[formcontrolname=code]').fill(await lastCodeSentTo(email));
    await page.getByRole('button', { name: 'Valider mon compte' }).click();
    await page.getByRole('link', { name: 'Me connecter' }).click();
    await page.locator('[formcontrolname=identifier]').fill(`+33614${stamp}`);
    await page.locator('[formcontrolname=password]').fill(password);
    await page.getByRole('button', { name: 'Me connecter' }).click();

    await page.getByRole('link', { name: 'Cheikh' }).click();
    await page.getByRole('link', { name: 'Mes établissements' }).click();
    await page.getByRole('link', { name: 'Ouvrir un établissement' }).click();
    await page.locator('[formcontrolname=name]').fill(`Parc ${stamp}`);
    await page.getByText('Informations facultatives').click();
    await page.locator('[formcontrolname=ninea]').fill('001234567');
    await page.locator('[formcontrolname=rccm]').fill('SN-DKR-2026-A-1');
    await page.locator('[formcontrolname=phone]').fill('+221 33 800 00 00');
    await page.locator('[formcontrolname=cityId]').selectOption({ label: 'Dakar' });
    await page.locator('[formcontrolname=districtId]').selectOption({ label: 'Almadies' });
    await page.locator('[formcontrolname=address]').fill('Route des Almadies');
    await page.getByRole('button', { name: 'Envoyer la demande' }).click();

    await expect(page.getByRole('heading', { name: `Parc ${stamp}`, level: 1 })).toBeVisible();
    await expect(page.getByText('Dossier incomplet')).toBeVisible();
    const pdf = { name: 'piece.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.7') };
    for (const [index, type] of ['NINEA', 'RCCM', 'CNI_GERANT'].entries()) {
      await page.locator(`input[data-type=${type}]`).setInputFiles(pdf);
      // Une pièce à la fois, comme à l'écran : les boutons sont grisés pendant l'envoi.
      await expect(page.getByRole('button', { name: 'Consulter' })).toHaveCount(index + 1);
    }
    await expect(page.getByText('Dossier complet')).toBeVisible();

    const png = Buffer.from(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhWpRkwAAAABJRU5ErkJggg==',
      'base64',
    );
    await page
      .locator('input[data-type=photo]')
      .setInputFiles({ name: 'facade.png', mimeType: 'image/png', buffer: png });
    const photo = page.getByRole('img', { name: 'Photo 1 de l’établissement' });
    await expect(photo).toBeVisible();
    expect((await page.request.get((await photo.getAttribute('src'))!)).ok()).toBe(true);

    const tab = page.waitForEvent('popup');
    await page.getByRole('button', { name: 'Consulter' }).first().click();
    await (await tab).close();

    // F-ADM-02, F-ADM-11 : l'administrateur la traite dans un autre navigateur.
    const adminContext = await browser.newContext();
    const admin = await adminContext.newPage();
    await admin.goto('/connexion');
    await admin.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await admin.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await admin.getByRole('button', { name: 'Me connecter' }).click();
    await admin.getByRole('link', { name: 'Administration' }).click();
    await expect(admin.getByRole('heading', { name: 'À traiter', level: 1 })).toBeVisible();
    await admin.getByRole('link', { name: `Parc ${stamp}` }).click();
    await admin.getByRole('button', { name: 'Valider' }).click();
    await expect(admin.getByText('Établissement validé.')).toBeVisible();
    await admin.getByRole('button', { name: 'Attribuer le badge « vérifié »' }).click();
    await expect(admin.getByText('Badge attribué.')).toBeVisible();
    await adminContext.close();

    await page.reload();
    await expect(page.getByText('Validé', { exact: true })).toBeVisible();
    await expect(page.getByText('Vérifié', { exact: true })).toBeVisible();

    // F-PRO-02 : profil modifié librement ; changer le NINEA retire le badge tout de suite.
    await page.getByRole('link', { name: 'Modifier le profil' }).click();
    await expect(page.getByRole('heading', { name: 'Profil', level: 1 })).toBeVisible();
    await page.getByText('Adresse, description et NINEA / RCCM').click();
    await page.locator('[formcontrolname=ninea]').fill('999999999');
    await expect(page.getByText('retirera le badge')).toBeVisible();
    await page.getByText('Horaires d’ouverture').first().click();
    await page.getByLabel('Lundi : ouverture').fill('08:00');
    await page.getByLabel('Lundi : fermeture').fill('19:00');
    await page.getByText('Services et paiement').click();
    await page.getByLabel('Lavage').check();
    await page.getByLabel('J’accepte le paiement direct').check();
    await page.getByRole('button', { name: 'Enregistrer le profil' }).click();
    await expect(page.getByText('Profil enregistré.')).toBeVisible();
    await expect(page.getByText('Vérifié', { exact: true })).toBeHidden();
    await expect(page.getByLabel('Lundi : ouverture')).toHaveValue('08:00');

    // F-PRO-10, 11, 12 : un véhicule au modèle absent du référentiel, ses photos et une pièce.
    await page.getByRole('link', { name: 'Véhicules', exact: true }).click();
    await page.getByRole('link', { name: 'Ajouter un véhicule' }).click();
    await page.getByLabel('Mon modèle n’est pas dans la liste').check();
    await page.locator('[formcontrolname=brandName]').fill(`Marque ${stamp}`);
    await page.locator('[formcontrolname=modelName]').fill('Essai');
    await page.locator('[formcontrolname=plateNumber]').fill(`dk ${stamp}`);
    await page.locator('[formcontrolname=year]').fill('2020');
    await page.getByRole('button', { name: 'Continuer' }).click();
    await page
      .locator('input[data-type=photos]')
      .setInputFiles(
        [1, 2, 3].map((n) => ({ name: `${n}.png`, mimeType: 'image/png', buffer: png })),
      );
    await expect(page.getByText('Photos enregistrées.')).toBeVisible();
    await expect(page.getByRole('img', { name: `Photo de Marque ${stamp} Essai` })).toHaveCount(3);
    await page.getByRole('button', { name: 'Étape suivante' }).click();
    await page.locator('input[data-type=CARTE_GRISE]').setInputFiles(pdf);
    await expect(page.getByText('Document envoyé.')).toBeVisible();

    // F-ADM-02 : document à vérifier et modèle à ajouter.
    const reviewContext = await browser.newContext();
    const review = await reviewContext.newPage();
    await review.goto('/connexion');
    await review.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await review.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await review.getByRole('button', { name: 'Me connecter' }).click();
    await review.getByRole('link', { name: 'Administration' }).click();
    await review
      .getByRole('link', { name: `Marque ${stamp} Essai` })
      .first()
      .click();
    await review.getByRole('button', { name: 'Valider' }).click();
    await expect(review.getByText('Vérifié', { exact: true })).toBeVisible();
    await review.locator('[formcontrolname=categoryId]').selectOption({ label: 'SUV' });
    await review.getByRole('button', { name: 'Ajouter au référentiel' }).click();
    await expect(review.getByRole('button', { name: 'Ajouter au référentiel' })).toBeHidden();
    await reviewContext.close();

    await page.getByRole('link', { name: 'Retour aux véhicules' }).click();
    await expect(page.getByRole('link', { name: `Marque ${stamp} Essai · 2020` })).toBeVisible();

    // F-PRO-20, F-PRO-24 : annonce de location. Sans badge, elle passe en modération.
    await page.getByRole('link', { name: `Marque ${stamp} Essai · 2020` }).click();
    await page.getByRole('link', { name: 'Mettre en location' }).click();
    await page.locator('[formcontrolname=price]').fill('25000');
    await page.getByRole('button', { name: 'Publier l’annonce' }).click();
    // Il manque le carburant et la boîte.
    await expect(page.getByText('Complétez la fiche du véhicule avant de publier.')).toBeVisible();
    await page.getByRole('link', { name: 'Compléter le véhicule' }).click();
    await page.locator('[formcontrolname=fuel]').selectOption('DIESEL');
    await page.locator('[formcontrolname=gearbox]').selectOption('MANUELLE');
    await page.getByRole('button', { name: 'Enregistrer', exact: true }).click();
    await expect(page.getByText('Véhicule enregistré.')).toBeVisible();
    await page.getByRole('link', { name: 'Ouvrir', exact: true }).click();
    await page.getByRole('button', { name: 'Publier l’annonce' }).click();
    await expect(page.locator('[data-status]')).toHaveText('En modération');

    // F-ADM-20.
    const moderationContext = await browser.newContext();
    const moderation = await moderationContext.newPage();
    await moderation.goto('/connexion');
    await moderation.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await moderation.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await moderation.getByRole('button', { name: 'Me connecter' }).click();
    await moderation.getByRole('link', { name: 'Administration' }).click();
    await moderation.getByRole('link', { name: `Marque ${stamp} Essai 2020 à Dakar` }).click();
    await moderation.getByRole('button', { name: 'Approuver' }).click();
    await expect(moderation.locator('[data-status]')).toHaveText('Publiée');
    await moderationContext.close();

    await page.reload();
    await expect(page.locator('[data-status]')).toHaveText('Publiée');

    // F-CLI-11 : un visiteur sans compte le trouve par la recherche.
    const visitorContext = await browser.newContext();
    const visitor = await visitorContext.newPage();
    await visitor.goto(`/location-voiture/dakar?q=Marque+${stamp}`);
    await expect(
      visitor.getByRole('heading', { name: 'Location de voitures à Dakar' }),
    ).toBeVisible();
    await expect(visitor.getByText('1 véhicule disponible')).toBeVisible();
    await expect(
      visitor.getByRole('link', { name: new RegExp(`Marque ${stamp} Essai 2020 à Dakar`) }),
    ).toBeVisible();

    // F-CLI-14, F-CLI-15 : la fiche puis l'établissement, sans donnée privée.
    await visitor
      .getByRole('link', { name: new RegExp(`Marque ${stamp} Essai 2020 à Dakar`) })
      .click();
    await expect(
      visitor.getByRole('heading', { name: `Marque ${stamp} Essai 2020 à Dakar`, level: 1 }),
    ).toBeVisible();
    await expect(visitor.getByText(`DK${stamp}`)).toHaveCount(0);
    const address = visitor.url();
    await visitor
      .getByRole('link', { name: `Parc ${stamp}` })
      .first()
      .click();
    await expect(visitor.getByRole('heading', { name: `Parc ${stamp}`, level: 1 })).toBeVisible();
    await expect(visitor.getByRole('heading', { name: 'À louer (1)' })).toBeVisible();

    // F-CLI-10 : l'accueil la montre parmi les dernières annonces, avec ses liens vers la ville.
    await visitor.goto('/');
    await expect(
      visitor.getByRole('link', { name: new RegExp(`Marque ${stamp} Essai 2020 à Dakar`) }),
    ).toBeVisible();
    await expect(visitor.getByRole('link', { name: 'Location de voiture à Dakar' })).toBeVisible();

    // SEO-02 : une ancienne adresse redirige, une annonce inconnue répond 404.
    const code = address.slice(address.lastIndexOf('-') + 1);
    const old = await visitor.request.get(`${E2E.site}/vehicule/ancien-titre-${code}`, {
      maxRedirects: 0,
    });
    expect(old.status()).toBe(301);
    expect(old.headers()['location']).toContain(new URL(address).pathname);
    expect((await visitor.request.get(`${E2E.site}/vehicule/inconnu-zzzzzz`)).status()).toBe(404);

    // SEO-01, SEO-04, SEO-05, SEO-08, 15.2 : ce que lit un robot, dans le HTML rendu par le serveur.
    const html = await (await visitor.request.get(address)).text();
    expect(html).toContain(
      `<link rel="canonical" href="http://localhost:4200${new URL(address).pathname}"`,
    );
    expect(html).toContain('<meta name="robots" content="index, follow"');
    expect(html).toContain('property="og:title"');
    expect(html).toContain('"@type":"Car"');
    expect(html).toContain('"@type":"BreadcrumbList"');
    expect(html).toContain('<html lang="fr-SN"');
    const filtered = await (
      await visitor.request.get(`${E2E.site}/location-voiture/dakar?tri=prix-croissant`)
    ).text();
    expect(filtered).toContain('<meta name="robots" content="noindex, follow"');
    const robots = await (await visitor.request.get(`${E2E.site}/robots.txt`)).text();
    expect(robots).toContain('Disallow: /admin');
    const sitemap = await (await visitor.request.get(`${E2E.site}/sitemap.xml`)).text();
    expect(sitemap).toContain(new URL(address).pathname);

    // F-CLI-20 à F-CLI-24 (lot 3) : un autre client réserve en trois écrans, et paie en ligne.
    const clientEmail = `client.${stamp}@example.sn`;
    await visitor.goto('/inscription');
    await visitor.locator('[formcontrolname=firstName]').fill('Awa');
    await visitor.locator('[formcontrolname=lastName]').fill('Ndiaye');
    await visitor.locator('[formcontrolname=country]').selectOption('FR');
    await visitor.locator('[formcontrolname=phone]').fill(`615${stamp}`);
    await visitor.locator('[formcontrolname=email]').fill(clientEmail);
    await visitor.locator('[formcontrolname=password]').fill(password);
    await visitor.getByRole('button', { name: 'Créer mon compte' }).click();
    await visitor.locator('[formcontrolname=code]').fill(await lastCodeSentTo(clientEmail));
    await visitor.getByRole('button', { name: 'Valider mon compte' }).click();
    await visitor.getByRole('link', { name: 'Me connecter' }).click();
    await visitor.locator('[formcontrolname=identifier]').fill(`+33615${stamp}`);
    await visitor.locator('[formcontrolname=password]').fill(password);
    await visitor.getByRole('button', { name: 'Me connecter' }).click();
    await expect(visitor.getByRole('link', { name: 'Awa' })).toBeVisible();

    await visitor.goto(address);
    await visitor.getByRole('link', { name: 'Réserver', exact: true }).click();
    const day = (offset: number) => {
      const date = new Date(Date.now() + offset * 86_400_000);
      return `${date.toISOString().slice(0, 10)}T08:00`;
    };
    await visitor.getByLabel('Début de la location').fill(day(40));
    await visitor.getByLabel('Fin de la location').fill(day(43));
    await visitor.getByLabel('Date de naissance').fill('1990-05-10');
    await visitor.getByLabel('Date d’obtention du permis').fill('2012-03-01');
    await visitor.getByRole('button', { name: 'Voir le prix' }).click();
    await expect(visitor.getByText('Total à payer')).toBeVisible();
    await expect(visitor.getByText(/75[\s\u00a0]000[\s\u00a0]FCFA/).first()).toBeVisible();
    await expect(visitor.getByText('Paiement sécurisé')).toBeVisible();
    // F-CLI-05 : sans chauffeur, l'envoi des pièces est proposé, sans être obligatoire.
    await expect(visitor.getByText('Envoyer mes pièces maintenant (facultatif)')).toBeVisible();
    await visitor.getByRole('button', { name: 'Réserver et payer' }).click();

    await expect(visitor.getByText('Paiement attendu').first()).toBeVisible();
    await visitor.getByRole('button', { name: /^Payer/ }).click();
    await visitor.getByRole('button', { name: 'Le paiement réussit' }).click();
    await visitor.getByRole('link', { name: new RegExp(`Marque ${stamp} Essai`) }).click();
    await expect(
      visitor.getByText(/Confirmée|En attente de l’établissement/).first(),
    ).toBeVisible();
    await expect(visitor.getByText('Paiement attendu')).toBeHidden();

    // F-CLI-20 : les jours pris par cette réservation sont grisés dans le calendrier.
    await visitor.goto(address);
    await visitor.getByRole('link', { name: 'Réserver', exact: true }).click();
    // Nombre de clics calculé : boucler sur « le jour est-il affiché ? » dépasse le mois avant le rendu.
    const takenDay = day(41).slice(0, 10);
    const now = new Date();
    const months =
      (Number(takenDay.slice(0, 4)) - now.getUTCFullYear()) * 12 +
      Number(takenDay.slice(5, 7)) -
      (now.getUTCMonth() + 1);
    await expect(visitor.locator('[data-date]').first()).toBeVisible();
    for (let month = 0; month < months; month++) {
      await visitor.getByRole('button', { name: 'Mois suivant' }).click();
    }
    const taken = visitor.locator(`[data-date="${takenDay}"]`);
    await expect(taken).toHaveAttribute('data-state', 'blocked');
    await expect(taken).toBeDisabled();

    // 8.4, étape 5 : deux réservations en paiement direct, encaissées par l'établissement.
    const payDirect = async (from: number) => {
      await visitor.goto(address);
      await visitor.getByRole('link', { name: 'Réserver', exact: true }).click();
      await visitor.getByLabel('Début de la location').fill(day(from));
      await visitor.getByLabel('Fin de la location').fill(day(from + 3));
      await visitor.getByRole('button', { name: 'Voir le prix' }).click();
      await visitor.getByText('Paiement direct à l’établissement').click();
      await visitor.getByRole('button', { name: 'Réserver', exact: true }).click();
      await expect(visitor).toHaveURL(/\/mes-reservations\/[0-9a-f-]{36}$/);
      const url = visitor.url();
      const heading = visitor.getByRole('heading', { level: 1 });
      await expect(heading).toContainText(/\S/);
      const reference = (await heading.innerText()).match(/[A-Z0-9]+(?:-[A-Z0-9]+)+/)![0];
      // Rien n'est demandé tant que l'établissement n'a rien encaissé.
      await expect(visitor.getByText(/Avez-vous bien payé/)).toHaveCount(0);

      await page.goto('/espace/reservations');
      const card = page.locator('.resv__item', { hasText: reference });
      const accept = card.getByRole('button', { name: 'Accepter' });
      const received = card.getByRole('button', { name: 'Paiement reçu' });
      await expect(accept.or(received)).toBeVisible();
      if (await accept.isVisible()) {
        await accept.click();
      }
      await received.click();
      // F-PRO-34 : la date de l'encaissement est proposée à aujourd'hui.
      await expect(card.locator('[data-cash-date]')).toHaveValue(
        new Date().toISOString().slice(0, 10),
      );
      await card.getByRole('button', { name: 'Confirmer les espèces reçues' }).click();
      await expect(page.getByText('Paiement enregistré.')).toBeVisible();
      return url;
    };
    const question = visitor.getByText(
      /Avez-vous bien payé 75[\s\u00a0\u202f]000[\s\u00a0\u202f]FCFA/,
    );

    // « Non », depuis la page de la réservation.
    const contested = await payDirect(60);
    await visitor.goto(contested);
    await expect(question).toBeVisible();
    await visitor.getByRole('button', { name: 'Non', exact: true }).click();
    await expect(visitor.getByText('Merci de nous l’avoir signalé.')).toBeVisible();
    await visitor.reload();
    await expect(visitor.getByText(/Réservation|FCFA/).first()).toBeVisible();
    await expect(question).toHaveCount(0);

    // F-ADM-02 : l'administrateur voit la contestation dans « À traiter », ouvre la réservation et la traite.
    const disputeContext = await browser.newContext();
    const dispute = await disputeContext.newPage();
    await dispute.goto('/connexion');
    await dispute.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await dispute.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await dispute.getByRole('button', { name: 'Me connecter' }).click();
    await dispute.getByRole('link', { name: 'Administration' }).click();
    const alert = dispute
      .locator('[data-type=CASH_PAYMENT_DISPUTED]')
      .filter({ hasText: 'Paiement direct contesté par le client' });
    await expect(alert).toHaveCount(1);
    await expect(alert.getByRole('link', { name: /^Paiement / })).toBeVisible();
    await alert.getByRole('link', { name: /^Réservation RES-/ }).click();
    await expect(dispute.getByText('Contesté par le client')).toBeVisible();
    await dispute.getByRole('link', { name: 'Retour à « À traiter »' }).click();

    await alert.getByRole('button', { name: 'Marquer comme traitée' }).click();
    const save = alert.getByRole('button', { name: 'Enregistrer' });
    await expect(save).toBeDisabled();
    await alert.getByLabel('Annuler : l’établissement n’a rien reçu').check();
    await expect(save).toBeDisabled();
    await alert.getByLabel(/^Note/).fill('Aucun reçu fourni par l’établissement');
    await save.click();
    await expect(alert).toHaveCount(0);
    await dispute.getByRole('button', { name: 'Traitées' }).click();
    await expect(alert.getByText('Aucun reçu fourni par l’établissement')).toBeVisible();
    await expect(alert.getByText('Commission annulée')).toBeVisible();
    await disputeContext.close();

    // « Oui », depuis la notification.
    const confirmed = await payDirect(80);
    await visitor.goto('/mes-notifications');
    await expect(question).toHaveCount(1);
    await visitor.getByRole('button', { name: 'Oui', exact: true }).click();
    await expect(visitor.getByText('Merci, votre paiement est confirmé.')).toBeVisible();
    await visitor.goto(confirmed);
    await expect(visitor.getByText('Paiement direct à l’établissement')).toBeVisible();
    await expect(question).toHaveCount(0);

    // Étape 3.15 (F-CLI-05, F-ADM-12, RG-14) : sans identité vérifiée, le véhicule ne part pas.
    const cardOf = async (url: string) => {
      await visitor.goto(url);
      const heading = visitor.getByRole('heading', { level: 1 });
      await expect(heading).toContainText(/\S/);
      const reference = (await heading.innerText()).match(/[A-Z0-9]+(?:-[A-Z0-9]+)+/)![0];
      await page.goto('/espace/reservations');
      return page.locator('.resv__item', { hasText: reference });
    };
    // « Véhicule remis » ouvre l'état des lieux de départ (F-PRO-32) : 6 photos, kilométrage, carburant.
    const checkIn = async (card: Locator) => {
      await card.getByRole('button', { name: 'Véhicule remis' }).click();
      await page.locator('[data-mileage]').fill('45200');
      await page.locator('[data-fuel]').selectOption({ label: '6/8' });
      await page.locator('[data-photos]').setInputFiles(
        Array.from({ length: 6 }, (_, index) => ({
          name: `p${index}.png`,
          mimeType: 'image/png',
          buffer: png,
        })),
      );
      await expect(page.locator('[data-submit]')).toBeEnabled();
      await page.locator('[data-submit]').click();
    };
    const first = await cardOf(confirmed);
    await checkIn(first);
    await expect(page.getByText('L’identité du client n’est pas encore validée')).toBeVisible();

    // Première voie : le client envoie ses pièces depuis sa réservation, l'administrateur les valide.
    await visitor.goto(confirmed);
    const pieces = visitor.locator('[data-reservation-identity]');
    const idCard = pieces.locator('[data-identity=identity]');
    await idCard.locator('input[type=file]').setInputFiles(pdf);
    await expect(idCard.getByText('En cours de vérification')).toBeVisible();
    const license = pieces.locator('[data-identity=license]');
    await expect(license.locator('input[type=file]')).toBeDisabled();
    await license.locator('[data-license-expiry]').fill(day(900).slice(0, 10));
    await license.locator('input[type=file]').setInputFiles(pdf);
    await expect(license.getByText('En cours de vérification')).toBeVisible();

    const idContext = await browser.newContext();
    const reviewer = await idContext.newPage();
    await reviewer.goto('/connexion');
    await reviewer.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await reviewer.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await reviewer.getByRole('button', { name: 'Me connecter' }).click();
    await reviewer.getByRole('link', { name: 'Administration' }).click();
    await reviewer.getByRole('link', { name: 'Identités' }).click();
    const applicant = reviewer.locator('[data-identity-client]').filter({ hasText: 'Awa Ndiaye' });
    await applicant.locator('[data-document=CNI]').getByRole('button', { name: 'Valider' }).click();
    await expect(applicant.locator('[data-document=CNI]').getByText('Validée')).toBeVisible();
    await applicant
      .locator('[data-document=PERMIS]')
      .getByRole('button', { name: 'Valider' })
      .click();
    await expect(applicant).toHaveCount(0);
    await idContext.close();

    // « Mon compte » montre les mêmes pièces, validées.
    await visitor.goto('/mon-compte');
    await expect(visitor.locator('[data-identity=identity]').getByText('Validée')).toBeVisible();
    await expect(visitor.locator('[data-identity=license]').getByText('Validée')).toBeVisible();

    const verified = await cardOf(confirmed);
    await checkIn(verified);
    await expect(verified.getByRole('button', { name: 'Véhicule rendu' })).toBeVisible();

    // Seconde voie : un permis remplacé n'est plus validé ; l'établissement contrôle les originaux au guichet.
    await visitor.goto('/mon-compte');
    const replaced = visitor.locator('[data-identity=license]');
    await replaced.locator('[data-license-expiry]').fill(day(1200).slice(0, 10));
    await replaced.locator('input[type=file]').setInputFiles(pdf);
    await expect(replaced.getByText('En cours de vérification')).toBeVisible();

    const second = await cardOf(contested);
    await checkIn(second);
    await expect(page.getByText('L’identité du client n’est pas encore validée')).toBeVisible();
    await page.goto('/espace/reservations');
    await second.getByRole('button', { name: 'Identité du client' }).click();
    await second.locator('[data-counter-expiry]').fill(day(900).slice(0, 10));
    await second.getByRole('button', { name: 'J’ai vu les originaux' }).click();
    await expect(second.getByText('Identité vérifiée')).toBeVisible();
    await checkIn(second);
    await expect(second.getByRole('button', { name: 'Véhicule rendu' })).toBeVisible();

    // Étape 3.18 : reçu et historique (F-CLI-24, F-CLI-50), depuis le navigateur du client.
    await visitor.goto(confirmed);
    const receipt = visitor.waitForEvent('download');
    await visitor.locator('[data-receipt]').click();
    expect((await receipt).suggestedFilename()).toMatch(/^recu-RES-.*\.pdf$/);
    await visitor.goto('/mon-compte');
    await visitor.getByRole('link', { name: 'Mes paiements' }).click();
    await expect(visitor.locator('[data-history=payments]')).toContainText('Espèces');

    await visitorContext.close();

    // Étape 3.17 (F-PRO-15, F-PRO-30, F-PRO-60), sur un écran de téléphone.
    await page.setViewportSize({ width: 390, height: 844 });
    const fits = () =>
      page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);
    await page.goto('/espace/tableau-de-bord');
    await expect(page.locator('[data-tile=revenue]')).toContainText('FCFA');
    await expect(page.locator('[data-tile=after-commission]')).toContainText('FCFA');
    await expect(page.locator('[data-tile=occupancy]')).toContainText('%');
    await expect(page.locator('[data-tile=available]')).toContainText('sur 1');

    await page.goto('/espace/reservations');
    await page.locator('[data-filter-mode]').selectOption('EN_LIGNE');
    await expect(page.locator('.resv__item')).toHaveCount(1);
    await page.locator('[data-view=planning]').click();
    const planned = page.locator(`[data-planning-vehicle="Marque ${stamp} Essai"]`);
    await expect(planned.locator('[data-state]')).toHaveCount(7);
    await page.locator('[data-planning-date]').fill(day(41).slice(0, 10));
    await expect(planned.locator('[data-state=booked]').first()).toBeVisible();
    expect(await fits()).toBe(true);
    await page.locator('[data-scale=day]').click();
    const booked = planned.getByRole('link', { name: /Awa Ndiaye/ });
    await expect(booked).toBeVisible();
    await booked.click();
    await expect(page).toHaveURL(/reference=RES-/);
    await expect(page.locator('.resv__item')).toHaveCount(1);

    await page.goto('/espace');
    await page.getByRole('link', { name: `Marque ${stamp} Essai · 2020` }).click();
    await page.getByRole('link', { name: 'Maintenance de ce véhicule' }).click();
    await page.locator('input[name=start]').fill(day(39));
    await page.locator('input[name=end]').fill(day(44));
    await page.getByRole('button', { name: 'Bloquer ces dates' }).click();
    const conflict = page.locator('[data-conflicts]').getByRole('link', { name: /Awa Ndiaye/ });
    await expect(conflict).toHaveCount(1);
    expect(await fits()).toBe(true);
    await conflict.click();
    await expect(page.locator('.resv__item', { hasText: 'Awa Ndiaye' })).toHaveCount(1);

    // Étape 3.18 : relevé du propriétaire (F-PRO-61).
    await page.goto('/espace/finances');
    await expect(page.locator('[data-statement-totals]')).toContainText('FCFA');
    const statement = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Télécharger en PDF' }).click();
    expect((await statement).suggestedFilename()).toBe('releve.pdf');
    expect(await fits()).toBe(true);

    // F-ADM-33, F-PRO-63 : un règlement, sa fiche, un justificatif ajouté par l'administrateur et relu par le propriétaire.
    const settleContext = await browser.newContext();
    const settle = await settleContext.newPage();
    await settle.goto('/connexion');
    await settle.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await settle.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await settle.getByRole('button', { name: 'Me connecter' }).click();
    await settle.getByRole('link', { name: 'Administration' }).click();
    await settle.getByRole('link', { name: 'Finances' }).click();
    await settle.locator('a[href^="/admin/finances/"]:not([href*=remboursements])').first().click();
    await settle.locator('.bal__form button[type=submit]').click();
    await settle.locator('[data-settlement-sheet]').first().click();
    await expect(settle.locator('[data-settled-lines]')).toContainText(/Commission due\s+· RES-/);
    await settle.locator('input[type=file]').setInputFiles(pdf);
    await expect(settle.locator('[data-settlement-documents] li')).toHaveCount(1);
    await settleContext.close();

    await page.goto('/espace/finances');
    await page.getByRole('link', { name: 'Voir la fiche' }).first().click();
    await expect(page.locator('[data-settled-lines]')).toContainText(/RES-/);
    await expect(page.locator('input[type=file]')).toHaveCount(0);
    const proof = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Télécharger' }).click();
    expect((await proof).suggestedFilename()).toBe('justificatif.pdf');
    expect(await fits()).toBe(true);
  });
});
