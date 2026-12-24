import { expect, Page, test } from '@playwright/test';
import { spawnSync } from 'node:child_process';
import { resolve } from 'node:path';
import { lastSmsTo } from './support/sms';

/** Parcours du lot 5 : une place de parking, de la création au dépassement facturé (F-PRO-50 à 53, F-CLI-40 à 43). */

const PASSWORD = 'Parcours2026';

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

/** Raccourci : la validation d'un établissement a déjà son parcours au lot 2. */
function giveValidatedParking(phone: string, name: string): void {
  sql(`
    INSERT INTO user_roles (user_id, role) SELECT id, 'OWNER' FROM users WHERE phone = '${phone}';
    INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)
      SELECT u.id, 'PARKING', '${name}', lower(replace('${name}', ' ', '-')), u.phone, c.id, 'VALIDE'
      FROM users u, cities c WHERE u.phone = '${phone}' AND c.slug = 'dakar';`);
}

/** Maintenant à Dakar, au format d'un champ « date et heure » ; une minute avant pour être dans la période. */
function dakarNow(): string {
  const local = new Date(Date.now() - 60_000).toLocaleString('sv-SE', {
    timeZone: 'Africa/Dakar',
  });
  return local.replace(' ', 'T').slice(0, 16);
}

/**
 * Navigation dans l'application sans rechargement : un rechargement complet passe par le rendu serveur, qui ne connaît
 * pas la session et renvoie vers la connexion.
 */
async function open(page: Page, path: string): Promise<void> {
  const go = (target: string) =>
    page.evaluate((url) => {
      history.pushState({}, '', url);
      dispatchEvent(new PopStateEvent('popstate'));
    }, target);
  // Repasser par l'accueil de l'espace recharge la page, même si elle est déjà affichée.
  await go('/espace');
  await expect(page).toHaveURL(/\/espace$/);
  await go(path);
  await expect(page).toHaveURL(new RegExp(`${path}$`));
}

test.describe('Places de parking (F-PRO-50 à 53, F-CLI-40 à 43, 8.7)', () => {
  test('création de la place, réservation payée en ligne, entrée, sortie avec dépassement facturé', async ({
    browser,
    page,
  }) => {
    test.setTimeout(300_000);
    const stamp = Date.now().toString().slice(-6);
    const owner = `773${stamp}`;
    const client = `774${stamp}`;
    const name = `Parc places ${stamp}`;
    const plate = `DK-${stamp.slice(0, 3)}-ZZ`;

    const context = await browser.newContext();
    const staff = await context.newPage();
    await register(staff, 'Awa', owner);
    await register(page, 'Cheikh', client);
    giveValidatedParking(`+221${owner}`, name);

    // F-PRO-50, F-PRO-51 : une place avec son numéro, son type, sa taille et un seul tarif.
    await open(staff, '/espace/places');
    await staff.locator('[data-spot-number]').fill('A1');
    await staff.locator('[data-spot-hour]').fill('500');
    await staff.locator('[data-spot-add]').click();
    const cell = staff.locator('[data-spot]').first();
    await expect(cell).toHaveAttribute('data-state', 'LIBRE');
    await expect(cell).toContainText('Principale');

    // F-CLI-40, F-CLI-41 : le client trouve la place, la réserve deux heures et paie en ligne.
    await page.goto('/place-parking');
    await expect(page.locator('[data-spot-result]').filter({ hasText: name })).toHaveCount(1);
    await page
      .locator('[data-spot-result]')
      .filter({ hasText: name })
      .locator('[data-spot-choose]')
      .click();
    await page.locator('[data-booking-quantity]').fill('2');
    await page.locator('[data-booking-start]').fill(dakarNow());
    await page.locator('[data-booking-plate]').fill(plate);
    await page.locator('[data-booking-confirm]').click();
    await page.getByRole('button', { name: 'Le paiement réussit' }).click();
    await expect(page).toHaveURL(/\/mes-places/);
    const booking = page.locator('[data-spot-booking]').first();
    await expect(booking).toContainText('Confirmée');
    await expect(booking.locator('[data-funds]')).toContainText('bloqué');
    // F-CLI-43 : le QR code de la place s'affiche.
    await expect(booking.locator('[data-qr] img')).toBeVisible();
    // 2 h × 500 FCFA payés en ligne, commission « place » figée sur la réservation.
    expect(sql(`SELECT total_amount FROM spot_bookings WHERE plate_number = '${plate}'`)).toBe(
      '1000',
    );

    // F-PRO-52 : le plan montre la place réservée.
    await open(staff, '/espace/places');
    await expect(staff.locator('[data-spot]').first()).toHaveAttribute('data-state', 'RESERVEE');

    // F-PRO-53 : l'entrée se saisit par l'immatriculation.
    await open(staff, '/espace/scanner');
    await staff.locator('[data-plate]').fill(plate.toLowerCase());
    await staff.locator('[data-plate-search]').click();
    await staff.locator('[data-spot-entry]').click();
    await expect(staff.locator('[data-spot-exit]')).toBeVisible();
    await open(staff, '/espace/places');
    await expect(staff.locator('[data-spot]').first()).toHaveAttribute('data-state', 'OCCUPEE');

    // Le véhicule reste 61 minutes de trop : deux heures entamées sont facturées sur place.
    sql(`UPDATE spot_bookings SET start_at = now() - interval '181 minutes', end_at = now() - interval '61 minutes'
         WHERE plate_number = '${plate}'`);
    await open(staff, '/espace/scanner');
    await staff.locator('[data-plate]').fill(plate);
    await staff.locator('[data-plate-search]').click();
    await staff.locator('[data-spot-exit]').click();
    await expect(staff.locator('[data-spot-overstay]')).toContainText('2 h');
    expect(
      sql(
        `SELECT overstay_hours || ' ' || overstay_amount FROM spot_bookings WHERE plate_number = '${plate}'`,
      ),
    ).toBe('2 1000');
    // Commission de 10 % sur le dépassement, due par l'établissement ; les 1 000 FCFA payés en ligne attendent la fin.
    expect(
      sql(
        `SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE' AND transaction_type = 'PLACE'
         AND transaction_id IN (SELECT id FROM spot_bookings WHERE plate_number = '${plate}')`,
      ),
    ).toBe('100');

    // Le client voit le dépassement sur sa réservation. Il quitte la page puis y revient pour recharger la liste : passer
    // par l'espace des établissements, comme `open`, le renvoie là où il est déjà, sans rechargement.
    const visit = (target: string) =>
      page.evaluate((url) => {
        history.pushState({}, '', url);
        dispatchEvent(new PopStateEvent('popstate'));
      }, target);
    await visit('/mes-favoris');
    await expect(page).toHaveURL(/\/mes-favoris$/);
    await visit('/mes-places');
    await expect(page).toHaveURL(/\/mes-places$/);
    await expect(page.locator('[data-overstay]').first()).toContainText('2 h');
    await context.close();
  });
});
