import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideApi } from '../../api';
import { provideI18n } from '../../core/i18n/provide-i18n';
import { ReservationReturnFees } from './reservation-return-fees';

const fees = (status: string, total = 70375) => ({
  id: 'f1',
  lateFee: 9375,
  kmFee: 15000,
  fuelFee: 6000,
  damagesFee: 40000,
  total,
  lateMinutes: 125,
  extraKm: 150,
  fuelGap: 3,
  settlement: 'EN_LIGNE',
  withheld: 0,
  status,
});

@Component({
  imports: [ReservationReturnFees],
  template: '<pm-reservation-return-fees reservationId="r1" />',
})
class Host {}

@Component({
  imports: [ReservationReturnFees],
  template: '<pm-reservation-return-fees reservationId="r1" [staff]="true" />',
})
class StaffHost {}

describe('Frais du retour (RG-17)', () => {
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

  it('le client paie en ligne des frais qui l’attendent, dégâts indiqués à part', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    http.expectOne('/api/v1/me/reservations/r1/return-fees').flush([fees('A_PAYER')]);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('[data-to-pay]')).not.toBeNull();
    expect(element.textContent).toContain('Dégâts');
    element.querySelector<HTMLButtonElement>('[data-pay-fees]')!.click();
    const request = http.expectOne('/api/v1/me/payments/initiate');
    expect(request.request.body).toEqual({
      reservationId: 'f1',
      transactionType: 'FRAIS',
      channel: 'WAVE',
    });
    request.flush({ reference: 'PAY-1' });
  });

  it('des frais réglés ne se paient plus ; l’établissement ne voit jamais le bouton', async () => {
    const http = TestBed.inject(HttpTestingController);
    const settled = TestBed.createComponent(Host);
    settled.detectChanges();
    http.expectOne('/api/v1/me/reservations/r1/return-fees').flush([fees('REGLE')]);
    settled.detectChanges();
    expect((settled.nativeElement as HTMLElement).querySelector('[data-pay-fees]')).toBeNull();

    const staff = TestBed.createComponent(StaffHost);
    staff.detectChanges();
    http.expectOne('/api/v1/owner/reservations/r1/return-fees').flush([fees('A_PAYER')]);
    staff.detectChanges();
    expect((staff.nativeElement as HTMLElement).querySelector('[data-pay-fees]')).toBeNull();
  });

  it('sans frais, le dit simplement', async () => {
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    http.expectOne('/api/v1/me/reservations/r1/return-fees').flush([fees('REGLE', 0)]);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Aucun frais');
  });
});
