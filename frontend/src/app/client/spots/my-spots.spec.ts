import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { MySpots } from './my-spots';

const BASE = 'http://localhost:8080/api/v1/me';
const TERMS = { windowHours: 24, beforePercent: 100, afterPercent: 50 };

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
    http.expectOne('http://localhost:8080/api/v1/public/spots/cancellation-terms').flush(TERMS);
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

  it('relit la liste tant qu’un paiement en ligne n’est pas confirmé (webhook après le retour)', () => {
    vi.useFakeTimers();
    try {
      const { root, http, fixture } = render([booking('EN_ATTENTE_PAIEMENT')]);
      expect(root.querySelector('[data-spot-pay]')).not.toBeNull();

      vi.advanceTimersByTime(5000);
      http.expectOne(`${BASE}/spot-bookings`).flush([booking('CONFIRMEE')]);
      http.expectOne(`${BASE}/spot-subscriptions`).flush([]);
      fixture.detectChanges();

      expect(root.querySelector('[data-spot-pay]')).toBeNull();
      // Plus rien à attendre : aucune relecture de plus.
      vi.advanceTimersByTime(60000);
      http.expectNone(`${BASE}/spot-bookings`);
    } finally {
      vi.useRealTimers();
    }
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

  it('F-CLI-41 : montre la règle d’une place au mois avant le paiement, avec les valeurs des réglages', () => {
    const { root } = render([booking('EN_ATTENTE_PAIEMENT', { unit: 'MOIS' })]);
    expect(root.querySelector('[data-cancel-terms]')).not.toBeNull();
  });

  it('F-CLI-41 : à l’heure et au jour, aucune règle au mois n’est montrée', () => {
    const { root } = render([booking('EN_ATTENTE_PAIEMENT')]);
    expect(root.querySelector('[data-cancel-terms]')).toBeNull();
  });

  it('F-CLI-41 : annuler montre le montant remboursé, puis envoie ce montant', () => {
    const { root, http, fixture } = render([booking('CONFIRMEE', { unit: 'MOIS' })]);
    (root.querySelector('[data-spot-cancel]') as HTMLButtonElement).click();
    http
      .expectOne(`${BASE}/spot-bookings/b1/cancel-quote`)
      .flush({ refundPercent: 50, refundAmount: 30000, keptAmount: 30000 });
    fixture.detectChanges();
    expect(root.querySelector('[data-cancel-amount]')?.textContent).toContain(
      'mySpots.cancelPartial',
    );
    (root.querySelector('[data-cancel-confirm]') as HTMLButtonElement).click();
    const cancel = http.expectOne(`${BASE}/spot-bookings/b1/cancel`);
    expect(cancel.request.body).toEqual({ expectedRefundAmount: 30000 });
    cancel.flush(booking('ANNULEE_CLIENT'));
    http.expectOne(`${BASE}/spot-bookings`).flush([]);
    http.expectOne(`${BASE}/spot-subscriptions`).flush([]);
  });

  it('F-CLI-41 : si le montant a changé (409), rien n’est annulé et le nouveau montant est montré', () => {
    const { root, http, fixture } = render([booking('CONFIRMEE', { unit: 'MOIS' })]);
    (root.querySelector('[data-spot-cancel]') as HTMLButtonElement).click();
    http
      .expectOne(`${BASE}/spot-bookings/b1/cancel-quote`)
      .flush({ refundPercent: 100, refundAmount: 60000, keptAmount: 0 });
    fixture.detectChanges();
    (root.querySelector('[data-cancel-confirm]') as HTMLButtonElement).click();
    http
      .expectOne(`${BASE}/spot-bookings/b1/cancel`)
      .flush({ code: 'REFUND_CHANGED' }, { status: 409, statusText: 'Conflict' });
    http
      .expectOne(`${BASE}/spot-bookings/b1/cancel-quote`)
      .flush({ refundPercent: 50, refundAmount: 30000, keptAmount: 30000 });
    fixture.detectChanges();
    expect(root.querySelector('[data-spot-error]')?.textContent).toContain('mySpots.refundChanged');
    expect(root.querySelector('[data-cancel-panel]')).not.toBeNull();
    http.expectNone(`${BASE}/spot-bookings`);
  });
});
