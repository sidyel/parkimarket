import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerContext } from './owner-context';
import { OwnerScan } from './owner-scan';

describe('Scan du QR code (F-PRO-36)', () => {
  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideI18n(),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideApi(''),
      ],
    }),
  );

  async function scan(status: string) {
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(OwnerScan);
    fixture.detectChanges();
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const code = element.querySelector<HTMLInputElement>('[data-code]')!;
    code.value = 'PKM-abc';
    code.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    element.querySelector<HTMLFormElement>('[data-scan-form]')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne('/api/v1/owner/parkings/p1/qr/scan');
    expect(request.request.body).toEqual({ code: 'PKM-abc' });
    request.flush({ reservationId: 'r1', reference: 'RES-1', status, clientName: 'Awa' });
    return navigate;
  }

  it('une réservation confirmée ouvre la remise du véhicule', async () => {
    const navigate = await scan('CONFIRMEE');
    expect(navigate).toHaveBeenCalledWith(['/espace/reservations', 'r1', 'remise']);
  });

  it('une autre réservation ouvre la liste sur sa référence', async () => {
    const navigate = await scan('EN_COURS');
    expect(navigate).toHaveBeenCalledWith(['/espace/reservations'], {
      queryParams: { reference: 'RES-1' },
    });
  });

  const booking = (status: string, extra: object = {}) => ({
    id: 'b1',
    reference: 'PLA-2026-000001',
    spotNumber: 'A1',
    plateNumber: 'DK-1-A',
    status,
    overstayHours: 0,
    overstayAmount: 0,
    ...extra,
  });

  async function fill(selector: string, value: string, fixture: { detectChanges(): void }) {
    const element = (fixture as unknown as { nativeElement: HTMLElement }).nativeElement;
    const input = element.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  it('F-PRO-53 : le QR code d’une place propose l’entrée, puis la sortie', async () => {
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(OwnerScan);
    fixture.detectChanges();
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    await fill('[data-code]', 'PKP-abc', fixture);
    await fixture.whenStable();
    element.querySelector<HTMLFormElement>('[data-scan-form]')!.dispatchEvent(new Event('submit'));
    http
      .expectOne('/api/v1/owner/parkings/p1/spot-bookings/scan')
      .flush({ booking: booking('CONFIRMEE'), action: 'ENTRY' });
    fixture.detectChanges();

    element.querySelector<HTMLButtonElement>('[data-spot-entry]')!.click();
    http.expectOne('/api/v1/owner/spot-bookings/b1/entry').flush(booking('EN_COURS'));
    fixture.detectChanges();
    expect(element.querySelector('[data-spot-entry]')).toBeNull();

    element.querySelector<HTMLButtonElement>('[data-spot-exit]')!.click();
    http
      .expectOne('/api/v1/owner/spot-bookings/b1/exit')
      .flush(booking('TERMINEE', { overstayHours: 2, overstayAmount: 1000 }));
    fixture.detectChanges();
    expect(element.querySelector('[data-spot-overstay]')).not.toBeNull();
  });

  it('F-PRO-53 : le véhicule se trouve aussi par son immatriculation', async () => {
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(OwnerScan);
    fixture.detectChanges();
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    await fill('[data-plate]', 'dk-1-a', fixture);
    await fixture.whenStable();
    element.querySelector<HTMLFormElement>('[data-plate-form]')!.dispatchEvent(new Event('submit'));
    const request = http.expectOne((req) =>
      req.url.startsWith('/api/v1/owner/parkings/p1/spot-bookings/by-plate'),
    );
    expect(request.request.params.get('plate')).toBe('dk-1-a');
    request.flush([{ booking: booking('CONFIRMEE'), action: 'ENTRY' }]);
    fixture.detectChanges();
    expect(element.querySelector('[data-spot-entry]')).not.toBeNull();
  });
});
