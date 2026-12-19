import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap, provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerCheckIn } from './owner-check-in';

const png = (name: string) =>
  new File([new Uint8Array([137, 80, 78, 71])], name, { type: 'image/png' });

let deposit = false;

describe('Véhicule remis : état des lieux de départ (F-PRO-32)', () => {
  beforeEach(() => {
    deposit = false;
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
                return convertToParamMap(deposit ? { caution: '100000' } : {});
              },
            },
          },
        },
      ],
    });
  });

  async function open() {
    const fixture = TestBed.createComponent(OwnerCheckIn);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, element: fixture.nativeElement as HTMLElement };
  }

  async function addPhotos(fixture: Awaited<ReturnType<typeof open>>['fixture'], count: number) {
    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '[data-photos]',
    )!;
    const files = Array.from({ length: count }, (_, i) => png(`p${i}.png`));
    Object.defineProperty(input, 'files', { value: files, configurable: true });
    input.dispatchEvent(new Event('change'));
    await new Promise((resolve) => setTimeout(resolve, 20));
    fixture.detectChanges();
  }

  it('ne valide pas la remise sans six photos', async () => {
    const { fixture, element } = await open();
    const submit = element.querySelector<HTMLButtonElement>('[data-submit]')!;
    expect(submit.disabled).toBe(true);

    await addPhotos(fixture, 5);
    expect(element.querySelector('[data-photo-count]')?.textContent).toContain('5');
    expect(submit.disabled).toBe(true);

    await addPhotos(fixture, 1);
    expect(submit.disabled).toBe(false);
  });

  it('envoie kilométrage, carburant, dommages et photos, puis revient aux réservations', async () => {
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const { fixture, element } = await open();
    await addPhotos(fixture, 6);

    const mileage = element.querySelector<HTMLInputElement>('[data-mileage]')!;
    mileage.value = '45200';
    mileage.dispatchEvent(new Event('input'));
    const fuel = element.querySelector<HTMLSelectElement>('[data-fuel]')!;
    fuel.selectedIndex = 7; // « 6/8 »
    fuel.dispatchEvent(new Event('change'));
    const damages = element.querySelector<HTMLTextAreaElement>('textarea[name=damages]')!;
    damages.value = 'Rayure aile gauche\n\nPare-chocs fendu';
    damages.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();

    element.querySelector<HTMLFormElement>('[data-check-in]')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne((r) => r.url === '/api/v1/owner/reservations/r1/check-in');
    expect(request.request.params.get('mileage')).toBe('45200');
    expect(request.request.params.get('fuelLevel')).toBe('6');
    expect(request.request.params.getAll('damages')?.map(decodeURIComponent)).toEqual([
      'Rayure aile gauche',
      'Pare-chocs fendu',
    ]);
    expect((request.request.body as FormData).getAll('photos')).toHaveLength(6);
    request.flush({});
    expect(navigate).toHaveBeenCalledWith(['/espace/reservations']);
  });

  it('explique le refus quand l’identité du client n’est pas validée (RG-14)', async () => {
    const http = TestBed.inject(HttpTestingController);
    const { fixture, element } = await open();
    await addPhotos(fixture, 6);
    element.querySelector<HTMLFormElement>('[data-check-in]')!.dispatchEvent(new Event('submit'));
    http
      .expectOne((r) => r.url === '/api/v1/owner/reservations/r1/check-in')
      .flush({ code: 'IDENTITY_NOT_VERIFIED' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(element.textContent).toContain('identité du client n’est pas encore validée');
  });

  it('propose de noter la caution reçue seulement quand il y en a une (8.2)', async () => {
    const without = await open();
    expect(without.element.querySelector('[data-deposit-received]')).toBeNull();
    without.fixture.destroy();

    deposit = true;
    vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const http = TestBed.inject(HttpTestingController);
    const { fixture, element } = await open();
    await addPhotos(fixture, 6);
    element.querySelector<HTMLInputElement>('[data-deposit-received]')!.click();
    fixture.detectChanges();
    element.querySelector<HTMLFormElement>('[data-check-in]')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne((r) => r.url === '/api/v1/owner/reservations/r1/check-in');
    expect(request.request.params.get('depositReceived')).toBe('true');
    request.flush({});
  });
});
