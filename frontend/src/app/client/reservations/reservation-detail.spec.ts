import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { ReservationDetail } from './reservation-detail';

const BASE = 'http://localhost:8080/api/v1/me/reservations/r1';

const reservation = (deadlines: object) => ({
  id: 'r1',
  reference: 'RES-2026-000001',
  status: 'NON_PRESENTE',
  paymentMode: 'EN_LIGNE',
  totalAmount: 75000,
  onlineAmount: 75000,
  options: [],
  deadlines,
});

/** 8.4 : le client peut contester son absence avant l'heure limite. */
describe('ReservationDetail : contester une absence', () => {
  function render(deadlines: object) {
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
    http.expectOne(BASE).flush(reservation(deadlines));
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
});
