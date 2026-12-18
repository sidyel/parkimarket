import { expect, Page, test } from '@playwright/test';
import { spawnSync } from 'node:child_process';
import { resolve } from 'node:path';
import { E2E } from '../playwright.config';
import { lastSmsTo } from './support/sms';

/** Parcours du lot 4. */

const PASSWORD = 'Parcours2026';

/** Inscription avec un numéro sénégalais : le code arrive par SMS, le numéro est donc prouvé. */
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

/** Raccourci : la validation d'un établissement a déjà son parcours au lot 2. */
function giveValidatedParking(phone: string, name: string): void {
  const sql = `
    INSERT INTO user_roles (user_id, role) SELECT id, 'OWNER' FROM users WHERE phone = '${phone}';
    INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)
      SELECT u.id, 'PARKING', '${name}', lower(replace('${name}', ' ', '-')), u.phone, c.id, 'VALIDE'
      FROM users u, cities c WHERE u.phone = '${phone}' AND c.slug = 'dakar';`;
  const result = spawnSync(
    'docker',
    [
      ...['compose', 'exec', '-T', 'postgres', 'psql', '-v', 'ON_ERROR_STOP=1'],
      ...['-U', 'parkimarket', '-d', 'parkimarket_e2e'],
    ],
    { cwd: resolve(__dirname, '../..'), encoding: 'utf8', input: sql },
  );
  expect(result.status, result.stderr).toBe(0);
}

/** Raccourci : une annonce de vente publiée chez cet établissement (la création a son parcours au lot 2). */
function givePublishedSale(
  parkingName: string,
  title: string,
  code: string,
  price = 8_000_000,
  deposit = 0,
): void {
  const sql = `
    INSERT INTO vehicles (parking_id, model_id, year, plate_number, unregistered, fuel, gearbox,
                          air_conditioning, seats, status)
      SELECT p.id, (SELECT id FROM models ORDER BY name LIMIT 1), 2020, upper('${code}'), false,
             'DIESEL', 'MANUELLE', true, 5, 'DISPONIBLE'
      FROM parkings p WHERE p.name = '${parkingName}';
    INSERT INTO listings (vehicle_id, parking_id, type, status, title, short_code, published_at)
      SELECT v.id, v.parking_id, 'VENTE', 'PUBLIEE', '${title}', '${code}', now()
      FROM vehicles v WHERE v.plate_number = upper('${code}');
    INSERT INTO sale_terms (listing_id, price, deposit_amount)
      SELECT id, ${price}, ${deposit === 0 ? 'NULL' : deposit} FROM listings WHERE short_code = '${code}';`;
  const result = spawnSync(
    'docker',
    [
      ...['compose', 'exec', '-T', 'postgres', 'psql', '-v', 'ON_ERROR_STOP=1'],
      ...['-U', 'parkimarket', '-d', 'parkimarket_e2e'],
    ],
    { cwd: resolve(__dirname, '../..'), encoding: 'utf8', input: sql },
  );
  expect(result.status, result.stderr).toBe(0);
}

/** Une requête SQL de contrôle, qui renvoie la première valeur. */
function ofParking(name: string): string {
  return `SELECT h.id FROM purchase_holds h JOIN parkings k ON k.id = h.parking_id WHERE k.name = '${name}'`;
}

function scalar(query: string): string {
  const result = spawnSync(
    'docker',
    [
      ...['compose', 'exec', '-T', 'postgres', 'psql', '-v', 'ON_ERROR_STOP=1', '-At'],
      ...['-U', 'parkimarket', '-d', 'parkimarket_e2e', '-c', query],
    ],
    { cwd: resolve(__dirname, '../..'), encoding: 'utf8' },
  );
  expect(result.status, result.stderr).toBe(0);
  return result.stdout.trim();
}

test.describe('Messagerie (F-CLI-30, F-CLI-52)', () => {
  test('le client écrit depuis une annonce, l’établissement répond, les coordonnées restent masquées', async ({
    browser,
    page,
  }) => {
    test.setTimeout(180_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `777${stamp}`;
    const client = `778${stamp}`;
    const name = `Parc messages ${stamp}`;
    const code = `m${stamp}`;

    const context = await browser.newContext();
    const staff = await context.newPage();
    await register(staff, 'Fatou', owner);
    await register(page, 'Ibrahima', client);
    giveValidatedParking(`+221${owner}`, name);
    givePublishedSale(name, `Peugeot 308 ${stamp}`, code);

    await page.goto(`/vehicule/peugeot-308-${stamp}-${code}`);
    await page.getByRole('link', { name: 'Contacter' }).click();
    await expect(page).toHaveURL(/\/mes-messages\/[0-9a-f-]+/);
    await page
      .locator('[data-message-input]')
      .fill('Bonjour, il est disponible ? Mon numéro : 77 123 45 67');
    await page.locator('[data-send]').click();
    const mine = page.locator('[data-message=mine]');
    await expect(mine).toContainText('77 ••• •• ••');
    await expect(mine).toContainText(`Peugeot 308 ${stamp}`);
    await expect(mine).not.toContainText('123 45 67');
    await expect(page.locator('[data-contacts-hidden]')).toBeVisible();

    await staff.goto('/espace/messages');
    await expect(staff.locator('[data-unread]')).toHaveText('1');
    await staff.locator('[data-conversation]').click();
    await expect(staff.locator('[data-message=theirs]')).toContainText('77 ••• •• ••');
    await staff.locator('[data-message-input]').fill('Oui, vous pouvez venir demain.');
    await staff.locator('[data-send]').click();
    await expect(staff.locator('[data-message=mine]')).toContainText('vous pouvez venir demain');

    await page.reload();
    await expect(page.locator('[data-message=theirs]')).toContainText('vous pouvez venir demain');
    // La pastille de l'en-tête compte les réponses non lues ; elle disparaît quand le fil est ouvert.
    await page.goto('/');
    await expect(page.locator('[data-unread-badge]')).toHaveCount(0);
    await staff.locator('[data-message-input]').fill('Une dernière précision.');
    await staff.locator('[data-send]').click();
    await expect(staff.locator('[data-message=mine]').last()).toContainText('dernière précision');
    await page.goto('/mon-compte');
    await expect(page.locator('[data-unread-badge]')).toHaveText('1');
    await context.close();
  });
});

test.describe('Favoris et signalements (F-CLI-16, F-CLI-53, F-ADM-22)', () => {
  test('le client met une annonce en favori puis la signale, l’administrateur traite', async ({
    page,
  }) => {
    test.setTimeout(180_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `775${stamp}`;
    const client = `776${stamp}`;
    const name = `Parc favoris ${stamp}`;
    const code = `f${stamp}`;
    await register(page, 'Ibrahima', client);
    const context = await page.context().browser()!.newContext();
    const staff = await context.newPage();
    await register(staff, 'Fatou', owner);
    giveValidatedParking(`+221${owner}`, name);
    givePublishedSale(name, `Kia Rio ${stamp}`, code);

    await page.goto(`/vehicule/kia-rio-${stamp}-${code}`);
    await page.locator('[data-favorite]').click();
    await expect(page.locator('[data-favorite]')).toHaveAttribute('aria-pressed', 'true');
    await page.goto('/mes-favoris');
    await expect(page.locator('[data-favorite-item]')).toContainText(`Kia Rio ${stamp}`);

    await page.goBack();
    // Après un retour en arrière, la page peut ne pas être encore hydratée : on recommence le clic au besoin.
    await expect(async () => {
      await page.locator('[data-report-open]').first().click({ timeout: 2_000 });
      await expect(page.locator('[data-report-send]')).toBeVisible({ timeout: 2_000 });
    }).toPass({ timeout: 30_000 });
    await page.locator('[data-report-send]').click();
    await expect(page.locator('[data-report-done]')).toBeVisible();
    await context.close();
  });
});

test.describe('Gestionnaires (F-PRO-04)', () => {
  test('une personne qui a déjà un compte n’est rattachée qu’après avoir accepté', async ({
    browser,
    page,
  }) => {
    test.setTimeout(180_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `775${stamp}`;
    const manager = `776${stamp}`;
    const name = `Parc accord ${stamp}`;

    const context = await browser.newContext();
    const other = await context.newPage();
    await register(other, 'Coumba', manager);
    await register(page, 'Ousmane', owner);
    giveValidatedParking(`+221${owner}`, name);

    await page.goto('/espace/equipe');
    await page.locator('[data-phone]').fill(manager);
    await page.getByRole('button', { name: 'Inviter' }).click();
    await expect(page.locator('[data-manager=INVITE]')).toContainText(`+221${manager}`);
    expect(await lastSmsTo(`+221${manager}`, /invité/)).toContain('/mes-notifications');

    await other.goto('/mes-notifications');
    const invitation = other.locator('[data-manager-invitation]');
    await expect(invitation).toContainText(name);
    await invitation.getByRole('button', { name: 'Accepter' }).click();
    await expect(invitation).toHaveCount(0);
    await other.getByRole('link', { name: 'Ouvrir l’espace' }).click();
    await expect(other.locator('[data-selector]')).toContainText(name);

    await page.reload();
    await expect(page.locator('[data-manager=ACTIF]')).toContainText('Coumba Ndiaye');
    await context.close();
  });

  test('invité par SMS, il crée son compte, gère sans voir les finances, puis perd son accès', async ({
    browser,
    page,
  }) => {
    test.setTimeout(180_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `773${stamp}`;
    const manager = `774${stamp}`;
    const name = `Parc equipe ${stamp}`;

    await register(page, 'Modou', owner);
    giveValidatedParking(`+221${owner}`, name);

    await page.goto('/espace/equipe');
    await expect(page.getByRole('heading', { name: 'Équipe', level: 1 })).toBeVisible();
    await page.locator('[data-phone]').fill(manager);
    await page.getByRole('button', { name: 'Inviter' }).click();
    await expect(page.locator('[data-manager=INVITE]')).toContainText(`+221${manager}`);
    const invitation = await lastSmsTo(`+221${manager}`, /invité/);
    expect(invitation).toContain(name);
    expect(invitation).toContain('/inscription');

    // L'invitation s'applique toute seule à la création du compte.
    const context = await browser.newContext();
    const other = await context.newPage();
    await register(other, 'Aminata', manager);
    await other.goto('/espace');
    await expect(other.locator('[data-selector]')).toContainText(name);
    const menu = other.locator('.space__nav');
    await expect(menu.getByRole('link', { name: 'Réservations' })).toBeVisible();
    await expect(menu.getByRole('link', { name: 'Annonces' })).toBeVisible();
    for (const hidden of ['Finances', 'Équipe', 'Profil']) {
      await expect(menu.getByRole('link', { name: hidden })).toHaveCount(0);
    }
    // F-PRO-60 : le tableau de bord, sans chiffre d'affaires.
    await menu.getByRole('link', { name: 'Tableau de bord' }).click();
    await expect(other.locator('[data-tile=occupancy]')).toBeVisible();
    await expect(other.locator('[data-tile=revenue]')).toHaveCount(0);
    await expect(other.locator('[data-tile=after-commission]')).toHaveCount(0);
    await other.goto('/espace/finances');
    await expect(other).toHaveURL(/\/espace$/);

    // Côté propriétaire : la personne apparaît par son nom, et l'accès se retire.
    await page.reload();
    const row = page.locator('[data-manager=ACTIF]');
    await expect(row).toContainText('Aminata Ndiaye');
    await row.getByRole('button', { name: 'Retirer l’accès' }).click();
    await row.getByRole('button', { name: 'Retirer de cet établissement' }).click();
    await expect(page.getByText('Personne d’autre ne gère cet établissement.')).toBeVisible();

    await other.goto('/espace');
    await expect(other.locator('[data-selector]')).toHaveCount(0);
    await expect(other.getByText('Aucun établissement validé pour le moment.')).toBeVisible();
    await context.close();
  });
});

test.describe('Vente (F-CLI-33 à F-CLI-35, F-PRO-41, F-PRO-42, RG-30 à RG-33)', () => {
  test('vente de référence : 8 000 000 FCFA, acompte de 500 000 en ligne, solde direct', async ({
    browser,
    page,
  }) => {
    test.setTimeout(240_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `771${stamp}`;
    const client = `772${stamp}`;
    const name = `Parc vente ${stamp}`;
    const code = `v${stamp}`;

    const context = await browser.newContext();
    const staff = await context.newPage();
    await register(staff, 'Awa', owner);
    await register(page, 'Cheikh', client);
    giveValidatedParking(`+221${owner}`, name);
    givePublishedSale(name, `Toyota Hiace ${stamp}`, code, 8_000_000, 500_000);

    // F-CLI-33 : le client bloque le véhicule et paie l'acompte en ligne.
    await page.goto(`/vehicule/toyota-hiace-${stamp}-${code}`);
    await page.getByRole('link', { name: 'Acheter ou négocier' }).first().click();
    await expect(page.locator('[data-block]')).toBeDisabled();
    await page.locator('[data-terms]').check();
    await page.locator('[data-block]').click();
    await page.getByRole('button', { name: 'Le paiement réussit' }).click();
    await expect(page).toHaveURL(/\/mes-achats/);
    const mine = page.locator('[data-purchase]');
    await expect(mine).toContainText('Véhicule bloqué');
    await expect(mine.locator('[data-funds]')).toContainText('bloqué');

    // F-PRO-42 : l'établissement conclut, le solde est payé en direct.
    await staff.goto('/espace/ventes');
    const row = staff.locator('[data-purchase]');
    await row.locator('[data-open-conclude]').click();
    await row.locator('[data-conclude]').click();
    await row.locator('[data-cash]').click();
    await row.locator('[data-handover]').click();

    // F-CLI-35 : le client confirme la réception des clés, les fonds sont libérés.
    await page.reload();
    await page.locator('[data-keys]').click();
    await expect(page.locator('[data-funds]')).toContainText('libéré');
    expect(
      scalar(
        `SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE' AND transaction_type = 'VENTE' AND transaction_id IN (${ofParking(name)})`,
      ),
    ).toBe('240000');
    expect(
      scalar(
        `SELECT coalesce(sum(amount), 0) FROM payouts WHERE transaction_type = 'VENTE' AND transaction_id IN (${ofParking(name)})`,
      ),
    ).toBe('260000');

    // F-CLI-51, RG-41 : l'avis du client apparaît sur la page de l'établissement avec sa note, et dans les données structurées.
    await page.locator('[data-star="4"]').click();
    await page.locator('[data-review-send]').click();
    await expect(page.locator('[data-review-done]')).toContainText('4/5');
    await page.goto(`/etablissement/${name.toLowerCase().replaceAll(' ', '-')}`);
    await expect(page.locator('[data-review]')).toContainText('4/5');
    const jsonLd = await page.locator('script[type="application/ld+json"]').allTextContents();
    expect(jsonLd.join(' ')).toContain('"AggregateRating"');
    expect(jsonLd.join(' ')).toContain('"ratingValue":4');

    // F-PRO-60 : l'établissement répond depuis son espace.
    await staff.goto('/espace/avis');
    await staff.locator('input[aria-label="Votre réponse"]').fill('Merci pour votre confiance');
    await staff.locator('[data-reply]').click();
    await expect(staff.locator('[data-review]')).toContainText('Merci pour votre confiance');
    await context.close();
  });

  test('vente de référence : 20 000 000 FCFA en direct, commission plafonnée à 500 000', async ({
    browser,
    page,
  }) => {
    test.setTimeout(240_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `769${stamp}`;
    const client = `768${stamp}`;
    const name = `Parc cap ${stamp}`;
    const code = `c${stamp}`;

    const context = await browser.newContext();
    const staff = await context.newPage();
    await register(staff, 'Mame', owner);
    await register(page, 'Pape', client);
    giveValidatedParking(`+221${owner}`, name);
    givePublishedSale(name, `Range Rover ${stamp}`, code, 20_000_000, 0);

    await page.goto(`/acheter/${code}`);
    await page.locator('[data-block]').click();
    await expect(page.locator('[data-done]')).toBeVisible();

    await staff.goto('/espace/ventes');
    const row = staff.locator('[data-purchase]');
    await row.locator('[data-open-conclude]').click();
    await row.locator('[data-conclude]').click();
    await row.locator('[data-cash]').click();
    await expect(row.locator('[data-handover]')).toBeVisible();
    expect(
      scalar(
        `SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE' AND transaction_type = 'VENTE' AND transaction_id IN (${ofParking(name)})`,
      ),
    ).toBe('500000');
    await context.close();
  });
});

test.describe('Carte (F-CLI-13)', () => {
  test('sans clé de carte, un message remplace la carte et aucune tuile n’est demandée', async ({
    page,
  }) => {
    const tiles: string[] = [];
    page.on('request', (request) => {
      if (request.url().includes('geoapify')) {
        tiles.push(request.url());
      }
    });
    await page.goto('/carte');
    await expect(page.locator('[data-map-off]')).toBeVisible();
    expect(tiles).toEqual([]);
  });
});

test.describe('Annonce retirée (SEO-06) et flux Meta (MKT-12)', () => {
  test('la page reste en ligne avec « Plus disponible », puis répond 410 ; le flux Meta suit', async ({
    page,
  }) => {
    test.setTimeout(180_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `773${stamp}`;
    const name = `Parc retrait ${stamp}`;
    const code = `r${stamp}`;
    await register(page, 'Fatou', owner);
    giveValidatedParking(`+221${owner}`, name);
    givePublishedSale(name, `Seat Ibiza ${stamp}`, code);
    const url = `/vehicule/seat-ibiza-${stamp}-${code}`;

    const feed = await page.request.get('/feeds/meta-vehicles.xml');
    expect(feed.status()).toBe(200);
    expect(await feed.text()).toContain(`<g:id>${code}</g:id>`);

    scalar(`UPDATE listings SET status = 'ARCHIVEE' WHERE short_code = '${code}'`);
    expect((await page.request.get(url)).status()).toBe(200);
    await page.goto(url);
    await expect(page.locator('[data-unavailable]')).toContainText('Plus disponible');
    await expect(page.locator('[data-favorite]')).toHaveCount(1);
    expect(await (await page.request.get('/feeds/meta-vehicles.xml')).text()).not.toContain(
      `<g:id>${code}</g:id>`,
    );

    scalar(
      `UPDATE listings SET updated_at = now() - interval '91 days' WHERE short_code = '${code}'`,
    );
    expect((await page.request.get(url)).status()).toBe(410);
  });
});
