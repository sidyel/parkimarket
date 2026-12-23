import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { ReservationDetail } from './reservation-detail';

const BASE = 'http://localhost:8080/api/v1/me/reservations/r1';

const reservation = (deadlines: object, extra: object = {}) => ({
  id: 'r1',
  reference: 'RES-2026-000001',
  status: 'NON_PRESENTE',
  paymentMode: 'EN_LIGNE',
  totalAmount: 75000,
  onlineAmount: 75000,
  options: [],
  deadlines,
  end: '2030-01-01T00:00:00Z',
  ...extra,
});

/** 8.4 : le client peut contester son absence avant l'heure limite. */
describe('ReservationDetail : contester une absence', () => {
  function render(deadlines: object, extra: object = {}) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        provideTranslateService(),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'r1' }) } },
        },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(ReservationDetail);
    fixture.detectChanges();
    http.expectOne(BASE).flush(reservation(deadlines, extra));
    fixture.detectChanges();
    return { fixture, http, root: fixture.nativeElement as HTMLElement };
  }

  it('propose de contester tant que le délai court, et envoie la contestation', () => {
    const { fixture, http, root } = render({ noShowContest: '2026-12-26T10:00:00Z' });
    expect(root.querySelector('[data-no-show-contest]')).not.toBeNull();
    (root.querySelector('[data-contest-no-show]') as HTMLButtonElement).click();
    http.expectOne(`${BASE}/no-show-contest`).flush(reservation({}));
    fixture.detectChanges();
    expect(root.querySelector('[data-no-show-contest]')).toBeNull();
    expect(root.querySelector('[data-no-show-contested]')).not.toBeNull();
  });

  it('ne propose rien quand le délai est passé ou la contestation déjà faite', () => {
    const { root } = render({});
    expect(root.querySelector('[data-no-show-contest]')).toBeNull();
    expect(root.querySelector('[data-contest-no-show]')).toBeNull();
  });

  it('affiche « Absence annulée » quand l’administrateur a annulé l’absence', () => {
    const { root } = render({}, { noShowDecision: 'ANNULEE' });
    expect(root.textContent).toContain('reservations.noShowCancelled');
    expect(root.textContent).not.toContain('reservations.status.NON_PRESENTE');
  });

  it('après la fin prévue, plus d’annulation et un message vers l’établissement (9.6)', () => {
    const { root } = render(
      {},
      { status: 'CONFIRMEE', end: '2020-01-01T00:00:00Z', start: '2019-12-30T00:00:00Z' },
    );
    expect(root.querySelector('[data-cancel-after-end]')).not.toBeNull();
    expect(root.textContent).not.toContain('reservations.cancel');
  });

  it('avant la fin prévue, l’annulation reste proposée', () => {
    const { root } = render({}, { status: 'CONFIRMEE' });
    expect(root.querySelector('[data-cancel-after-end]')).toBeNull();
    expect(root.textContent).toContain('reservations.cancel');
  });
});
