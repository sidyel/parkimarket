import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideApi } from '../api';
import { provideI18n } from '../core/i18n/provide-i18n';
import { OwnerContext } from './owner-context';
import { OwnerCounter } from './owner-counter';

describe('Réservation au guichet (F-PRO-35)', () => {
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

  it('seuls le téléphone et le véhicule sont obligatoires, puis ouvre la remise', async () => {
    const http = TestBed.inject(HttpTestingController);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    TestBed.inject(OwnerContext).selectedId.set('p1');
    const fixture = TestBed.createComponent(OwnerCounter);
    fixture.detectChanges();
    http.expectOne('/api/v1/owner/parkings/p1/listings').flush([
      { id: 'l1', type: 'LOCATION', status: 'PUBLIEE', title: 'Toyota Corolla' },
      { id: 'l2', type: 'VENTE', status: 'PUBLIEE', title: 'À vendre' },
    ]);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    // Une seule location publiée : le véhicule est préchoisi.
    const submit = element.querySelector<HTMLButtonElement>('[data-submit]')!;
    expect(submit.disabled).toBe(true);

    const phone = element.querySelector<HTMLInputElement>('[data-phone]')!;
    phone.value = '+221771234567';
    phone.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    await fixture.whenStable();
    element
      .querySelector<HTMLFormElement>('[data-counter-form]')!
      .dispatchEvent(new Event('submit'));
    const request = http.expectOne('/api/v1/owner/reservations/counter');
    expect(request.request.body.phone).toBe('+221771234567');
    expect(request.request.body.listingId).toBe('l1');
    expect(request.request.body.clientName).toBeUndefined();
    request.flush({ id: 'r1', reference: 'RES-2026-000001', newAccount: true });
    fixture.detectChanges();
    expect(element.querySelector('[data-counter-done]')!.textContent).toContain('RES-2026-000001');
    element.querySelector<HTMLButtonElement>('[data-handover]')!.click();
    expect(navigate).toHaveBeenCalledWith(['/espace/reservations', 'r1', 'remise']);
  });
});
