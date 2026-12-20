import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { MySpots } from './my-spots';

const BASE = 'http://localhost:8080/api/v1/me';

const booking = (status: string, extra: object = {}) => ({
  id: 'b1',
  reference: 'PLA-2026-000001',
  spotId: 's1',
  spotNumber: 'A1',
  parkingId: 'p1',
  parkingName: 'Parking Plateau',
  plateNumber: 'DK-1-A',
  unit: 'JOUR',
  quantity: 1,
  startAt: '2026-12-25T08:00:00Z',
  endAt: '2026-12-26T08:00:00Z',
  status,
  paymentMode: 'EN_LIGNE',
  totalAmount: 4000,
  onlineAmount: 4000,
  overstayHours: 0,
  overstayAmount: 0,
  ...extra,
});

/** F-CLI-41, F-CLI-42 : mes places et mes abonnements. */
describe('MySpots', () => {
  function render(bookings: object[], subscriptions: object[] = []) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        provideTranslateService(),
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(MySpots);
    fixture.detectChanges();
    http.expectOne(`${BASE}/spot-bookings`).flush(bookings);
    http.expectOne(`${BASE}/spot-subscriptions`).flush(subscriptions);
    fixture.detectChanges();
    return { fixture, http, root: fixture.nativeElement as HTMLElement };
  }

  it('propose de payer une réservation en attente et de l’annuler', () => {
    const { root } = render([booking('EN_ATTENTE_PAIEMENT')]);
    expect(root.querySelector('[data-spot-pay]')).not.toBeNull();
    expect(root.querySelector('[data-spot-cancel]')).not.toBeNull();
  });

  it('une réservation terminée n’a plus d’action et montre l’état des fonds', () => {
    const { root } = render([booking('TERMINEE', { fundsState: 'LIBERES' })]);
    expect(root.querySelector('[data-spot-pay]')).toBeNull();
    expect(root.querySelector('[data-spot-cancel]')).toBeNull();
    expect(root.querySelector('[data-funds]')).not.toBeNull();
  });

  it('un abonnement actif peut être arrêté', () => {
    const { root, http, fixture } = render(
      [],
      [{ id: 'sub1', spotId: 's1', plateNumber: 'DK-1-A', status: 'ACTIVE' }],
    );
    (root.querySelector('[data-subscription-stop]') as HTMLButtonElement).click();
    http.expectOne(`${BASE}/spot-subscriptions/sub1/stop`).flush({});
    fixture.detectChanges();
    http.expectOne(`${BASE}/spot-bookings`).flush([]);
    http.expectOne(`${BASE}/spot-subscriptions`).flush([]);
  });
});
