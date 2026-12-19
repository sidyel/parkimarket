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
});
