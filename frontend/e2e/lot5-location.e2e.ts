import { expect, Page, test } from '@playwright/test';
import { spawnSync } from 'node:child_process';
import { resolve } from 'node:path';
import { E2E } from '../playwright.config';
import { lastSmsTo } from './support/sms';

/**
 * Parcours de location du lot 5 (5.13) : réservation, paiement, identité validée, check-in avec 6 photos, caution
 * reçue, check-out avec frais retenus sur la caution, puis litige ouvert par le client et tranché par l'administrateur
 * (remboursement partiel : RG-21, RG-17, 8.3).
 *
 * Montants du parcours : 2 jours à 40 000 FCFA = 80 000 FCFA payés en ligne ; caution de 100 000 ; commission de
 * location de 10 % ; frais de service de 0 %. Retour : carburant à 6/8 au lieu de 8/8 (2 huitièmes à 5 000 = 10 000) et
 * dégâts de 20 000, soit 30 000 retenus sur la caution. Litige : remboursement partiel de 10 000.
 */

const PASSWORD = 'Parcours2026';
// Une image de 1 pixel : le navigateur la réduit comme une vraie photo.
const PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
  'base64',
);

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

function sql(statements: string): string {
  const result = spawnSync(
    'docker',
    [
      ...['compose', 'exec', '-T', 'postgres', 'psql', '-v', 'ON_ERROR_STOP=1', '-At'],
      ...['-U', 'parkimarket', '-d', 'parkimarket_e2e'],
    ],
    { cwd: resolve(__dirname, '../..'), encoding: 'utf8', input: statements },
  );
  expect(result.status, result.stderr).toBe(0);
  return result.stdout.trim();
}

/** Navigation sans rechargement : un rechargement complet passe par le rendu serveur, qui ne connaît pas la session. */
async function open(page: Page, path: string): Promise<void> {
  const go = (target: string) =>
    page.evaluate((url) => {
      history.pushState({}, '', url);
      dispatchEvent(new PopStateEvent('popstate'));
    }, target);
  await go('/');
  await go(path);
  await expect(page).toHaveURL(new RegExp(`${path}$`));
}

/** Raccourcis de mise en place : la validation d'un établissement et la création d'une annonce ont leurs parcours (lot 2). */
function givePublishedRental(phone: string, name: string, code: string): void {
  sql(`
    INSERT INTO user_roles (user_id, role) SELECT id, 'OWNER' FROM users WHERE phone = '${phone}';
    INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)
      SELECT u.id, 'PARKING', '${name}', lower(replace('${name}', ' ', '-')), u.phone, c.id, 'VALIDE'
      FROM users u, cities c WHERE u.phone = '${phone}' AND c.slug = 'dakar';
    INSERT INTO rental_policies (parking_id, min_driver_age, min_license_years, auto_confirm, fuel_price_per_eighth)
      SELECT id, 21, 2, true, 5000 FROM parkings WHERE name = '${name}';
    INSERT INTO vehicles (parking_id, model_id, year, plate_number, unregistered, fuel, gearbox,
                          air_conditioning, seats, status)
      SELECT p.id, (SELECT id FROM models ORDER BY name LIMIT 1), 2021, upper('${code}'), false,
             'DIESEL', 'MANUELLE', true, 5, 'DISPONIBLE'
      FROM parkings p WHERE p.name = '${name}';
    INSERT INTO listings (vehicle_id, parking_id, type, status, title, short_code, published_at)
      SELECT v.id, v.parking_id, 'LOCATION', 'PUBLIEE', 'Renault Duster ${code}', '${code}', now()
      FROM vehicles v WHERE v.plate_number = upper('${code}');
    INSERT INTO rental_terms (listing_id, price_per_day, deposit, min_days, max_days)
      SELECT id, 40000, 100000, 1, 30 FROM listings WHERE short_code = '${code}';`);
}

/** Les pièces du client sont validées (leur dépôt et leur validation ont leur parcours, F-CLI-05, F-ADM-12). */
function validateIdentity(phone: string): void {
  sql(`
    INSERT INTO identity_documents (user_id, type, public_id, content_type, status, reviewed_at, expires_on)
      SELECT id, t.type, 'essai', 'image/png', 'VALIDE', now(), current_date + 3650
      FROM users, (VALUES ('CNI'), ('PERMIS')) AS t(type) WHERE phone = '${phone}';`);
}

function dakar(daysAhead: number, hour: number): string {
  const day = new Date(Date.now() + daysAhead * 86_400_000).toLocaleDateString('sv-SE', {
    timeZone: 'Africa/Dakar',
  });
  return `${day}T${String(hour).padStart(2, '0')}:00`;
}

const photos = (count: number) =>
  Array.from({ length: count }, (_, index) => ({
    name: `photo-${index + 1}.png`,
    mimeType: 'image/png',
    buffer: PNG,
  }));

/** Un montant affiché avec des espaces (normaux, insécables ou fines) entre les milliers. */
const amount = (value: string) => new RegExp(value.replace(/ /g, '[\\s\\u00a0\\u202f]'));

test.describe('Location de bout en bout (F-CLI-20 à 28, F-PRO-32, F-PRO-33, F-CLI-54, F-ADM-40, RG-17, RG-21)', () => {
  test('réservation payée, check-in à 6 photos, caution, check-out avec frais sur la caution, litige tranché', async ({
    browser,
    page,
  }) => {
    test.setTimeout(240_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `776${stamp}`;
    const client = `777${stamp}`;
    const name = `Parc location ${stamp}`;
    const code = `l${stamp}`;
    const reservation = () =>
      `SELECT id FROM reservations WHERE listing_id = (SELECT id FROM listings WHERE short_code = '${code}')`;

    const context = await browser.newContext();
    const staff = await context.newPage();
    await register(staff, 'Awa', owner);
    await register(page, 'Cheikh', client);
    givePublishedRental(`+221${owner}`, name, code);
    validateIdentity(`+221${client}`);

    // F-CLI-22, F-CLI-23 : le client choisit ses dates, voit le prix (2 jours × 40 000) et paie en ligne.
    await page.goto(`/reserver/${code}`);
    await page.locator('#booking-start').fill(dakar(30, 10));
    await page.locator('#booking-end').fill(dakar(32, 10));
    await page.locator('#booking-birth').fill('1990-01-01');
    await page.locator('#booking-license').fill('2015-01-01');
    await page.getByRole('button', { name: 'Voir le prix' }).click();
    await expect(page.locator('.pm-summary')).toContainText(amount('80 000'));
    await expect(page.locator('.pm-summary')).toContainText(amount('100 000')); // la caution
    await page.getByRole('button', { name: 'Réserver et payer' }).click();
    await page.getByRole('button', { name: /^Payer / }).click();
    await page.getByRole('button', { name: 'Le paiement réussit' }).click();
    await expect(page).toHaveURL(/\/mes-reservations/);
    const id = sql(reservation());
    expect(sql(`SELECT status || ' ' || total_amount FROM reservations WHERE id = '${id}'`)).toBe(
      'CONFIRMEE 80000',
    );

    // F-PRO-32 : check-in avec 6 photos, kilométrage, carburant à 8/8 ; la caution est notée reçue.
    await open(staff, '/espace/reservations');
    await staff.getByRole('button', { name: 'Véhicule remis' }).click();
    await expect(staff).toHaveURL(/\/remise/);
    await staff.locator('[data-mileage]').fill('10000');
    await staff.locator('[data-fuel]').selectOption({ index: 8 });
    await staff.locator('[data-photos]').setInputFiles(photos(6));
    await expect(staff.locator('[data-photo-count]')).toContainText('6');
    await staff.locator('[data-deposit-received]').check();
    await staff.locator('[data-submit]').click();
    await expect
      .poll(() => sql(`SELECT status FROM reservations WHERE id = '${id}'`))
      .toBe('EN_COURS');
    expect(sql(`SELECT deposit_received_at IS NOT NULL FROM reservations WHERE id = '${id}'`)).toBe(
      't',
    );

    // F-PRO-33, RG-15 à RG-17 : retour à 6/8 (10 000) avec 20 000 de dégâts, retenus sur la caution.
    await open(staff, '/espace/reservations');
    await staff.getByRole('button', { name: 'Véhicule rendu' }).click();
    await expect(staff).toHaveURL(/\/retour/);
    await staff.locator('[data-mileage]').fill('10400');
    await staff.locator('[data-fuel]').selectOption({ index: 6 });
    await staff.locator('[data-damages-amount]').fill('20000');
    await staff.locator('[data-damages-amount]').blur();
    await staff.locator('[data-photos]').setInputFiles(photos(6));
    const preview = staff.locator('[data-preview]');
    await expect(preview).toContainText(amount('10 000'));
    await expect(preview).toContainText(amount('20 000'));
    await expect(preview).toContainText(amount('30 000'));
    await staff.locator('[data-settlement=CAUTION]').check();
    await staff.locator('[data-submit]').click();
    await expect
      .poll(() => sql(`SELECT status FROM reservations WHERE id = '${id}'`))
      .toBe('TERMINEE');
    // 30 000 retenus sur 100 000 ; commission de 10 % sur le carburant seul (1 000), jamais sur les dégâts (RG-17).
    expect(sql(`SELECT deposit_withheld FROM reservations WHERE id = '${id}'`)).toBe('30000');
    expect(
      sql(
        `SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE' AND transaction_id IN (SELECT id FROM return_fees WHERE reservation_id = '${id}')`,
      ),
    ).toBe('1000');
    // Les fonds en ligne sont libérés : 8 000 de commission retenue, 72 000 à reverser.
    expect(
      sql(
        `SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE' AND transaction_id = '${id}'`,
      ),
    ).toBe('8000');
    expect(sql(`SELECT coalesce(sum(amount), 0) FROM payouts WHERE transaction_id = '${id}'`)).toBe(
      '72000',
    );

    // F-CLI-54 : le client ouvre un litige, les reversements non réglés sont bloqués.
    await open(page, `/mes-reservations/${id}`);
    await page.locator('[data-open-dispute]').click();
    await page.locator('[data-dispute-form] input').first().fill('Rayure sur la portière');
    await page
      .locator('[data-dispute-form] textarea')
      .first()
      .fill('Une rayure qui n’était pas là au départ');
    await page.locator('[data-submit-dispute]').click();
    await expect(page.locator('[data-dispute]')).toBeVisible();
    expect(sql(`SELECT status FROM reservations WHERE id = '${id}'`)).toBe('EN_LITIGE');
    expect(sql(`SELECT string_agg(status, ',') FROM payouts WHERE transaction_id = '${id}'`)).toBe(
      'BLOQUE',
    );

    // F-ADM-40 : l'administrateur rembourse 10 000 FCFA au client.
    const admin = await browser.newPage();
    await admin.goto('/connexion');
    await admin.locator('[formcontrolname=identifier]').fill(E2E.adminPhone);
    await admin.locator('[formcontrolname=password]').fill(E2E.adminNewPassword);
    await admin.getByRole('button', { name: 'Me connecter' }).click();
    await admin.getByRole('link', { name: 'Administration' }).click();
    const refuse = admin.getByRole('button', { name: 'Tout refuser' });
    if (await refuse.isVisible()) {
      await refuse.click();
    }
    await open(admin, '/admin/a-traiter');
    const alert = admin.locator('[data-type=RENTAL_DISPUTE]');
    await expect(alert).toHaveCount(1);
    await alert.getByRole('button', { name: 'Marquer comme traitée' }).click();
    await alert.getByLabel('Rembourser le client en partie').check();
    await alert.getByLabel(/Montant à rembourser/).fill('10000');
    await alert.locator('textarea').fill('Rayure constatée sur les photos du retour');
    await alert.getByRole('button', { name: 'Enregistrer' }).click();
    await expect(alert).toHaveCount(0); // l'alerte quitte la liste « À traiter »

    // RG-21 : 10 000 rendus sur 80 000 ; l'établissement garde 70 000, commission de 10 % = 7 000, reversement de 63 000.
    expect(sql(`SELECT status FROM reservations WHERE id = '${id}'`)).toBe('TERMINEE');
    expect(
      sql(
        `SELECT coalesce(sum(amount), 0) FROM refunds WHERE payment_id IN (SELECT id FROM payments WHERE transaction_id = '${id}')`,
      ),
    ).toBe('10000');
    expect(
      sql(
        `SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE' AND status <> 'ANNULEE' AND transaction_id = '${id}'`,
      ),
    ).toBe('7000');
    expect(
      sql(
        `SELECT coalesce(sum(amount), 0) FROM payouts WHERE transaction_id = '${id}' AND status <> 'ANNULE'`,
      ),
    ).toBe('63000');

    // Les montants affichés : le client voit la décision et son remboursement, l'établissement la même décision.
    await open(page, `/mes-reservations/${id}`);
    const decision = page.locator('[data-dispute-decision]');
    await expect(decision).toContainText('Remboursement partiel du client');
    await expect(decision).toContainText(amount('10 000'));
    await open(staff, '/espace/reservations');
    await staff.locator('[data-open-inspection]').first().click();
    await expect(staff.locator('[data-dispute-decision]').first()).toContainText(amount('10 000'));
    await context.close();
    await admin.close();
  });
});
