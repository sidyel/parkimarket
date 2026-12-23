import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerCheckOut } from './owner-check-out';

let held = false;

/** Kilométrage et carburant déclenchent chacun un calcul : on répond à tous avec le même résultat. */
function answer(http: HttpTestingController, body: object) {
  const calls = http.match((r) => r.url.endsWith('/check-out/preview'));
  expect(calls.length).toBeGreaterThan(0);
  calls.forEach((call) => call.flush(body));
}

const preview = (total: number) => ({
  lateFee: total ? 9375 : 0,
  kmFee: total ? 15000 : 0,
  fuelFee: total ? 6000 : 0,
  damagesFee: total ? 40000 : 0,
  total,
  lateMinutes: 125,
  extraKm: 150,
  fuelGap: 3,
});

describe('Véhicule rendu : état des lieux de retour et frais (F-PRO-33, RG-15 à RG-17)', () => {
  beforeEach(() => {
    held = false;
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap({ id: 'r1' }),
              get queryParamMap() {
                return convertToParamMap(held ? { caution: 'PERCUE' } : {});
              },
            },
          },
        },
      ],
    });
  });

  async function open() {
    const fixture = TestBed.createComponent(OwnerCheckOut);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  async function fill(fixture: Awaited<ReturnType<typeof open>>['fixture']) {
    const element = fixture.nativeElement as HTMLElement;
    const mileage = element.querySelector<HTMLInputElement>('[data-mileage]')!;
    mileage.value = '45950';
    mileage.dispatchEvent(new Event('input'));
    const fuel = element.querySelector<HTMLSelectElement>('[data-fuel]')!;
    fuel.selectedIndex = 4; // « 3/8 »
    fuel.dispatchEvent(new Event('change'));
    mileage.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('ne valide pas sans kilométrage ni carburant, puis montre les frais calculés', async () => {
    const http = TestBed.inject(HttpTestingController);
    const { fixture, element } = await open();
    expect(element.querySelector<HTMLButtonElement>('[data-submit]')!.disabled).toBe(true);
    expect(element.querySelector('[data-preview]')).toBeNull();

    await fill(fixture);
    answer(http, preview(70375));
    fixture.detectChanges();
    expect(element.querySelector('[data-preview]')?.textContent).toContain('Dégâts');
    expect(element.querySelector<HTMLButtonElement>('[data-submit]')!.disabled).toBe(false);
  });

  it('une réponse plus ancienne ne remplace jamais l’aperçu d’une saisie plus récente', async () => {
    const http = TestBed.inject(HttpTestingController);
    const { fixture, element } = await open();
    await fill(fixture);
    const calls = http.match((r) => r.url.endsWith('/check-out/preview'));
    expect(calls.length).toBeGreaterThan(1);
    // La dernière saisie répond d'abord (30 000), l'ancienne ensuite (10 000) : l'écran garde 30 000.
    calls[calls.length - 1].flush(preview(30000));
    calls.slice(0, -1).forEach((call) => call.flush(preview(10000)));
    fixture.detectChanges();
    expect(element.querySelector('[data-preview]')?.textContent).toContain('30');
    expect(element.querySelector('[data-preview]')?.textContent).not.toContain('10 000');
  });

  it('règle par défaut en espèces sans caution reçue, sur la caution sinon', async () => {
    const without = await open();
    await fill(without.fixture);
    answer(TestBed.inject(HttpTestingController), preview(70375));
    without.fixture.detectChanges();
    expect(without.element.querySelector('[data-settlement=CAUTION]')).toBeNull();
    expect(
      without.element.querySelector<HTMLInputElement>('[data-settlement=ESPECES]')!.checked,
    ).toBe(true);
    without.fixture.destroy();

    held = true;
    const withDeposit = await open();
    await fill(withDeposit.fixture);
    answer(TestBed.inject(HttpTestingController), preview(70375));
    withDeposit.fixture.detectChanges();
    expect(
      withDeposit.element.querySelector<HTMLInputElement>('[data-settlement=CAUTION]')!.checked,
    ).toBe(true);
  });

  it('envoie le règlement choisi puis revient aux réservations', async () => {
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    held = true;
    const { fixture, element } = await open();
    await fill(fixture);
    answer(http, preview(70375));
    fixture.detectChanges();
    element.querySelector<HTMLInputElement>('[data-settlement=EN_LIGNE]')!.click();
    fixture.detectChanges();
    element.querySelector<HTMLFormElement>('[data-check-out]')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne((r) => r.url === '/api/v1/owner/reservations/r1/check-out');
    expect(request.request.params.get('settlement')).toBe('EN_LIGNE');
    expect(request.request.params.get('mileage')).toBe('45950');
    request.flush({});
    expect(navigate).toHaveBeenCalledWith(['/espace/reservations']);
  });

  it('sans frais, aucun règlement n’est envoyé', async () => {
    const http = TestBed.inject(HttpTestingController);
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const { fixture, element } = await open();
    await fill(fixture);
    answer(http, preview(0));
    fixture.detectChanges();
    expect(element.querySelector('[data-settlement]')).toBeNull();
    element.querySelector<HTMLFormElement>('[data-check-out]')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne((r) => r.url === '/api/v1/owner/reservations/r1/check-out');
    expect(request.request.params.has('settlement')).toBe(false);
    request.flush({});
  });
});
