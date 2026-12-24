import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { ReservationExtensionPanel } from './reservation-extension';

const URL = 'http://localhost:8080/api/v1/me/reservations/r1';

const extension = (status: string, extra: object = {}) => ({
  status,
  previousEnd: '2026-12-26T08:00:00Z',
  newEnd: '2026-12-28T08:00:00Z',
  days: 5,
  supplement: 50000,
  commission: 5000,
  online: true,
  answerBy: '2026-12-25T20:00:00Z',
  ...extra,
});

/** F-CLI-27 : le client voit le prix avant de demander, puis paie le supplément une fois la demande acceptée. */
describe('ReservationExtensionPanel', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<ReservationExtensionPanel>;

  const create = (status: string) => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideTranslateService()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(ReservationExtensionPanel);
    fixture.componentRef.setInput('reservationId', 'r1');
    fixture.componentRef.setInput('status', status);
    fixture.detectChanges();
  };

  const root = () => fixture.nativeElement as HTMLElement;

  it('affiche le prix, puis envoie la demande', () => {
    create('EN_COURS');
    http.expectOne(`${URL}/extension`).flush({}, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(root().querySelector('[data-extension-request]')).toBeNull();

    const input = root().querySelector('input[type="datetime-local"]') as HTMLInputElement;
    input.value = '2026-12-28T08:00';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    (root().querySelector('[data-extension-price]') as HTMLButtonElement).click();
    http.expectOne(`${URL}/extend/quote`).flush({
      previousEnd: '',
      newEnd: '2026-12-28T08:00:00Z',
      days: 5,
      supplement: 50000,
      commission: 5000,
      online: true,
    });
    fixture.detectChanges();
    expect(root().querySelector('[data-extension-quote]')).not.toBeNull();

    (root().querySelector('[data-extension-request]') as HTMLButtonElement).click();
    const request = http.expectOne(`${URL}/extend`);
    expect(request.request.body).toEqual({ end: '2026-12-28T08:00' });
    request.flush(extension('DEMANDEE'));
    fixture.detectChanges();
    expect(root().querySelector('[data-extension-status="DEMANDEE"]')).not.toBeNull();
    // Une demande à la fois : le formulaire disparaît.
    expect(root().querySelector('input[type="datetime-local"]')).toBeNull();
    http.verify();
  });

  it('propose de payer le supplément une fois la demande acceptée', () => {
    create('EN_COURS');
    http
      .expectOne(`${URL}/extension`)
      .flush(extension('A_PAYER', { paymentExpiresAt: '2026-12-25T10:00:00Z' }));
    fixture.detectChanges();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);

    (root().querySelector('[data-extension-pay]') as HTMLButtonElement).click();
    const payment = http.expectOne('http://localhost:8080/api/v1/me/payments/initiate');
    expect(payment.request.body.reservationId).toBe('r1');
    payment.flush({ reference: 'P1', checkoutUrl: '/paiement/P1' });
    expect(navigate).toHaveBeenCalledWith('/paiement/P1');
    http.verify();
  });

  it('ne montre rien hors location sans demande', () => {
    create('TERMINEE');
    http.expectOne(`${URL}/extension`).flush({}, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(root().querySelector('[data-extension]')).toBeNull();
  });
});
